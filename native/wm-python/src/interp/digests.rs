//! SHA-3, SHAKE and BLAKE2 for `hashlib`: FIPS 202 and RFC 7693. The older
//! hashes come from their own crates.

const RC: [u64; 24] = [
    0x0000000000000001, 0x0000000000008082, 0x800000000000808A, 0x8000000080008000, 0x000000000000808B, 0x0000000080000001,
    0x8000000080008081, 0x8000000000008009, 0x000000000000008A, 0x0000000000000088, 0x0000000080008009, 0x000000008000000A,
    0x000000008000808B, 0x800000000000008B, 0x8000000000008089, 0x8000000000008003, 0x8000000000008002, 0x8000000000000080,
    0x000000000000800A, 0x800000008000000A, 0x8000000080008081, 0x8000000000008080, 0x0000000080000001, 0x8000000080008008,
];
const RHO: [u32; 24] = [1, 3, 6, 10, 15, 21, 28, 36, 45, 55, 2, 14, 27, 41, 56, 8, 25, 43, 62, 18, 39, 61, 20, 44];
const PI: [usize; 24] = [10, 7, 11, 17, 18, 3, 5, 16, 8, 21, 24, 4, 15, 23, 19, 13, 12, 2, 20, 14, 22, 9, 6, 1];

fn keccak(a: &mut [u64; 25]) {
    for rc in RC {
        let mut c = [0u64; 5];
        for x in 0..5 {
            c[x] = a[x] ^ a[x + 5] ^ a[x + 10] ^ a[x + 15] ^ a[x + 20];
        }
        for x in 0..5 {
            let d = c[(x + 4) % 5] ^ c[(x + 1) % 5].rotate_left(1);
            for y in (0..25).step_by(5) {
                a[y + x] ^= d;
            }
        }
        let mut last = a[1];
        for i in 0..24 {
            let next = a[PI[i]];
            a[PI[i]] = last.rotate_left(RHO[i]);
            last = next;
        }
        for y in (0..25).step_by(5) {
            let row = [a[y], a[y + 1], a[y + 2], a[y + 3], a[y + 4]];
            for x in 0..5 {
                a[y + x] = row[x] ^ (!row[(x + 1) % 5] & row[(x + 2) % 5]);
            }
        }
        a[0] ^= rc;
    }
}

/// [length] bytes of the sponge over [data]: [rate] bytes a block, [suffix]
/// what marks the end (SHA-3's 0x06, SHAKE's 0x1F).
fn sponge(data: &[u8], rate: usize, suffix: u8, length: usize) -> Vec<u8> {
    let mut a = [0u64; 25];
    let absorb = |a: &mut [u64; 25], block: &[u8]| {
        for (i, b) in block.iter().enumerate() {
            a[i / 8] ^= u64::from(*b) << (8 * (i % 8));
        }
        keccak(a);
    };
    let blocks = data.chunks_exact(rate);
    let mut end = blocks.remainder().to_vec();
    for block in blocks {
        absorb(&mut a, block);
    }
    end.push(suffix);
    end.resize(rate, 0);
    end[rate - 1] |= 0x80;
    absorb(&mut a, &end);
    let mut out = Vec::with_capacity(length + rate);
    loop {
        out.extend((0..rate).map(|i| (a[i / 8] >> (8 * (i % 8))) as u8));
        if out.len() >= length {
            out.truncate(length);
            return out;
        }
        keccak(&mut a);
    }
}

/// `sha3_224` to `sha3_512`, by name.
pub(crate) fn sha3(name: &str, data: &[u8]) -> Option<Vec<u8>> {
    let size = match name {
        "sha3_224" => 28,
        "sha3_256" => 32,
        "sha3_384" => 48,
        "sha3_512" => 64,
        _ => return None,
    };
    Some(sponge(data, 200 - 2 * size, 0x06, size))
}

/// [length] bytes of `shake_128` or `shake_256`.
pub(crate) fn shake(name: &str, data: &[u8], length: usize) -> Option<Vec<u8>> {
    match name {
        "shake_128" => Some(sponge(data, 168, 0x1F, length)),
        "shake_256" => Some(sponge(data, 136, 0x1F, length)),
        _ => None,
    }
}

const SIGMA: [[usize; 16]; 10] = [
    [0, 1, 2, 3, 4, 5, 6, 7, 8, 9, 10, 11, 12, 13, 14, 15],
    [14, 10, 4, 8, 9, 15, 13, 6, 1, 12, 0, 2, 11, 7, 5, 3],
    [11, 8, 12, 0, 5, 2, 15, 13, 10, 14, 3, 6, 7, 1, 9, 4],
    [7, 9, 3, 1, 13, 12, 11, 14, 2, 6, 5, 10, 4, 0, 15, 8],
    [9, 0, 5, 7, 2, 4, 10, 15, 14, 1, 11, 12, 6, 8, 3, 13],
    [2, 12, 6, 10, 0, 11, 8, 3, 4, 13, 7, 5, 15, 14, 1, 9],
    [12, 5, 1, 15, 14, 13, 4, 10, 0, 7, 6, 3, 9, 2, 8, 11],
    [13, 11, 7, 14, 12, 1, 3, 9, 5, 0, 15, 4, 8, 6, 2, 10],
    [6, 15, 14, 9, 11, 3, 0, 8, 12, 2, 13, 7, 1, 4, 10, 5],
    [10, 2, 8, 4, 7, 6, 1, 5, 15, 11, 9, 14, 3, 12, 13, 0],
];

/// Which words each of a round's eight mixes takes.
const MIX: [[usize; 4]; 8] = [
    [0, 4, 8, 12],
    [1, 5, 9, 13],
    [2, 6, 10, 14],
    [3, 7, 11, 15],
    [0, 5, 10, 15],
    [1, 6, 11, 12],
    [2, 7, 8, 13],
    [3, 4, 9, 14],
];

macro_rules! blake2 {
    ($name:ident, $word:ty, $count:ty, $rounds:expr, $turns:expr, $iv:expr) => {
        fn $name(param: &[u8], key: &[u8], data: &[u8], last_node: bool) -> Vec<u8> {
            const SIZE: usize = std::mem::size_of::<$word>();
            const BLOCK: usize = 16 * SIZE;
            const IV: [$word; 8] = $iv;
            const TURNS: [u32; 4] = $turns;
            let word = |b: &[u8], i: usize| <$word>::from_le_bytes(b[i * SIZE..(i + 1) * SIZE].try_into().expect("a word"));
            let mut h = IV;
            for (i, w) in h.iter_mut().enumerate() {
                *w ^= word(param, i);
            }
            // A key goes first, as a block of its own.
            let mut input = Vec::with_capacity(data.len() + BLOCK);
            if !key.is_empty() {
                input.extend_from_slice(key);
                input.resize(BLOCK, 0);
            }
            input.extend_from_slice(data);
            // The last block is never empty, unless there is nothing at all.
            let count = input.len().div_ceil(BLOCK).max(1);
            let total = input.len();
            input.resize(count * BLOCK, 0);
            for n in 0..count {
                let block = &input[n * BLOCK..(n + 1) * BLOCK];
                let last = n + 1 == count;
                let seen = (if last { total } else { (n + 1) * BLOCK }) as $count;
                let mut v = [0; 16];
                v[..8].copy_from_slice(&h);
                v[8..].copy_from_slice(&IV);
                v[12] ^= seen as $word;
                v[13] ^= (seen >> (8 * SIZE)) as $word;
                if last {
                    v[14] = !v[14];
                    if last_node {
                        v[15] = !v[15];
                    }
                }
                for round in 0..$rounds {
                    let s = &SIGMA[round % 10];
                    for (i, [a, b, c, d]) in MIX.into_iter().enumerate() {
                        v[a] = v[a].wrapping_add(v[b]).wrapping_add(word(block, s[2 * i]));
                        v[d] = (v[d] ^ v[a]).rotate_right(TURNS[0]);
                        v[c] = v[c].wrapping_add(v[d]);
                        v[b] = (v[b] ^ v[c]).rotate_right(TURNS[1]);
                        v[a] = v[a].wrapping_add(v[b]).wrapping_add(word(block, s[2 * i + 1]));
                        v[d] = (v[d] ^ v[a]).rotate_right(TURNS[2]);
                        v[c] = v[c].wrapping_add(v[d]);
                        v[b] = (v[b] ^ v[c]).rotate_right(TURNS[3]);
                    }
                }
                for i in 0..8 {
                    h[i] ^= v[i] ^ v[i + 8];
                }
            }
            let mut out: Vec<u8> = h.iter().flat_map(|w| w.to_le_bytes()).collect();
            out.truncate(usize::from(param[0]));
            out
        }
    };
}

blake2!(
    blake2b,
    u64,
    u128,
    12,
    [32, 24, 16, 63],
    [
        0x6A09E667F3BCC908, 0xBB67AE8584CAA73B, 0x3C6EF372FE94F82B, 0xA54FF53A5F1D36F1, 0x510E527FADE682D1, 0x9B05688C2B3E6C1F,
        0x1F83D9ABFB41BD6B, 0x5BE0CD19137E2179,
    ]
);
blake2!(
    blake2s,
    u32,
    u64,
    10,
    [16, 12, 8, 7],
    [0x6A09E667, 0xBB67AE85, 0x3C6EF372, 0xA54FF53A, 0x510E527F, 0x9B05688C, 0x1F83D9AB, 0x5BE0CD19]
);

/// `blake2b` or `blake2s` of [data]. [param] is the parameter block the hash
/// starts from (64 or 32 bytes): the digest's size, the key's, the salt and
/// the rest, as hashlib.py lays them out. None when it or [key] is the wrong size.
pub(crate) fn blake2(name: &str, param: &[u8], key: &[u8], data: &[u8], last_node: bool) -> Option<Vec<u8>> {
    match name {
        "blake2b" if param.len() == 64 && key.len() <= 64 && (1..=64).contains(&param[0]) => Some(blake2b(param, key, data, last_node)),
        "blake2s" if param.len() == 32 && key.len() <= 32 && (1..=32).contains(&param[0]) => Some(blake2s(param, key, data, last_node)),
        _ => None,
    }
}

#[cfg(test)]
mod tests {
    use super::*;

    fn hex(bytes: &[u8]) -> String {
        bytes.iter().map(|b| format!("{b:02x}")).collect()
    }

    /// Bytes 0, 1, 2, ... over and over, [n] of them.
    fn counted(n: usize) -> Vec<u8> {
        (0..n).map(|i| i as u8).collect()
    }

    /// Every digest here is CPython's, at lengths around each block's edge.
    #[test]
    fn sha3_and_shake_match_cpython() {
        for (name, n, want) in [
            ("sha3_224", 0, "6b4e03423667dbb73b6e15454f0eb1abd4597f9a1b078e3f5b5a6bc7"),
            ("sha3_224", 143, "64d0e8a1be3cf30ef6727b30a6e428f7f068d44634c943d277ad8e7f"),
            ("sha3_224", 144, "5be75e6a08f19913a1d8036c056cc4556b98dc90aeca3f2a0664dedc"),
            ("sha3_224", 145, "90b861ac1b1598459ad8337afa9933ce2f1a6f972c57daf8fc2737e4"),
            ("sha3_224", 500, "eb7d43dfd550ee5aff6159b3ccaee0715c9c36bbce1822ad7e26702e"),
            ("sha3_256", 0, "a7ffc6f8bf1ed76651c14756a061d662f580ff4de43b49fa82d80a4b80f8434a"),
            ("sha3_256", 135, "fded8fd9d6551c601eeb3b7c6bc5e5cfd8aad1d015b7e9aaa9c9b9475231d5e2"),
            ("sha3_256", 136, "cf3ccff92480a29160c2d38317c430e14749bfee1788106957dfe73f8c4930e5"),
            ("sha3_256", 137, "ce9d7dc90913ee5d92745019479a5352c6d6279bef18ed07dc0a83ee8084daca"),
            ("sha3_256", 500, "0f96259f82fb8c30d3d702e8a89a475d2e96690a5ee9892a48351864fb492aa5"),
            ("sha3_384", 0, "0c63a75b845e4f7d01107d852e4c2485c51a50aaaa94fc61995e71bbee983a2ac3713831264adb47fb6bd1e058d5f004"),
            ("sha3_384", 103, "1f91ee551ad18f268876d1fc262f137fe196580216c5193819a95ec5222537d2a658dd129c3d8080e65ec7460f1f4704"),
            ("sha3_384", 104, "5b8d0d5cf8b41be507be8fcbfcbdbac3a28eb368d430fed6780aaa78a93a8da4a6c50485949ca344f228be91a96005a3"),
            ("sha3_384", 105, "4a2f0a8f2f1f4cc4605cc2537e0be28cf8b465c30f0a54b494a7128ec54ee4e85706b5e47a5697344d15cbf85680cd40"),
            ("sha3_384", 500, "88587b396e4297ab27908fb4741a3259372e6dd8fa62b22912d0c60afc4eb89cfd6a7baa7f8690f6be874140b1d52713"),
            ("sha3_512", 0, "a69f73cca23a9ac5c8b567dc185a756e97c982164fe25859e0d1dcc1475c80a615b2123af1f5f94c11e3e9402c3ac558f500199d95b6d3e301758586281dcd26"),
            ("sha3_512", 71, "3ccc850d53a1287af7b4560b2ef0d43eb5d9a80d62a0e9cf1dbc040135921104d4395168e90bfc871773ebb34bca1bd67056e1cc7dc7a48ff7c3167d389f117c"),
            ("sha3_512", 72, "5d63f2bbe971a983ac6847480106e4e1264ee3a0befd79954914e1d86e795b2e18238f12fc5e46cb9cc78efdec610a93647cc04e1c23d8caaa6a58c21dd26c07"),
            ("sha3_512", 73, "921d9b7b2b0f3066a1646dbb058c979cb3925dec0f8c269faaa7f9648e73465ae55ec527257d5d5e1cfdbf5d6799bea1004b6186f5108c74e3b92fe924166558"),
            ("sha3_512", 500, "5c371829f774959d04ac4b4e49557e4355427407ca960a3acc9643bb5b13cb692bbe281f3f4137784551092b4613e016a4f1ff2714f8f67f97d11e3233a9b662"),
        ] {
            assert_eq!(hex(&sha3(name, &counted(n)).unwrap()), want, "{name} of {n} bytes");
        }
        for (name, n, length, want) in [
            ("shake_128", 0, 32, "7f9c2ba4e88f827d616045507605853ed73b8093f6efbc88eb1a6eacfa66ef26"),
            ("shake_128", 167, 7, "1e552791cc4e93"),
            ("shake_128", 168, 173, "f15277eb61c4908d44a2853f3cde071ae2ed7a23461fbe162a1a98cf6875059c06ffeebfca31afd9976e5592a3e7e5e94a665a8befa4b64a7f089cc0f357240320ad264522532b1759b38ec23b950e7af66e0a7515a7d233174ebb03300ad106b25f5405327efb384502fcb438f45553e1fed3387262b2641868dc9871903536fcd83d0776558a6efb637c906b17a4bddd9168c14854fd2afc0cbc09019d044e3a90e321231c3a61f4a0d48742"),
            ("shake_256", 0, 32, "46b9dd2b0ba88d13233b3feb743eeb243fcd52ea62b81b82b50c27646ed5762f"),
            ("shake_256", 135, 7, "c45dae624ad8a2"),
            ("shake_256", 136, 141, "b7ff4073b3f5a8eabd6e17705ca7f6761a31058f9df781a6a47e3a3063b9d67a757e8dbf043dac48d2154e46d59c0b9e8bc36ba035153691fbe83b9eff5dae4a0aa01d73c984c49adc271297af1baa96931f24ef47a11781fed7722a293e223647e4be704fd5d63ee4e15a4a7cf7ad586b561b840e6225e6aae344dbe9a15fb155e4fa2ab7d7df09be06d83195"),
        ] {
            assert_eq!(hex(&shake(name, &counted(n), length).unwrap()), want, "{name} of {n} bytes");
        }
        assert!(sha3("sha3_100", b"").is_none() && shake("shake_1", b"", 4).is_none());
    }

    #[test]
    fn blake2_matches_cpython() {
        // (name, data, key and digest sizes, salt and person as one run of bytes, the last node of a tree, digest)
        for (name, n, key, size, extra, last_node, want) in [
            ("blake2b", 0, 0, 64, 0, false, "786a02f742015903c6c6fd852552d272912f4740e15847618a86e217f71f5419d25e1031afee585313896444934eb04b903a685b1448b755d56f701afe9be2ce"),
            ("blake2b", 3, 0, 64, 0, false, "40a374727302d9a4769c17b5f409ff32f58aa24ff122d7603e4fda1509e919d4107a52c57570a6d94e50967aea573b11f86f473f537565c66f7039830a85d186"),
            ("blake2b", 128, 0, 64, 0, false, "2319e3789c47e2daa5fe807f61bec2a1a6537fa03f19ff32e87eecbfd64b7e0e8ccff439ac333b040f19b0c4ddd11a61e24ac1fe0f10a039806c5dcc0da3d115"),
            ("blake2b", 129, 0, 20, 0, false, "a7bf25f1599102ab631e3052e8303a2c097d1a7e"),
            ("blake2b", 0, 64, 64, 0, false, "10ebb67700b1868efb4417987acf4690ae9d972fb7a590c2f02871799aaa4786b5e996e8f0f4eb981fc214b005f42d2ff4233499391653df7aefcbc13fc51568"),
            ("blake2b", 300, 5, 16, 32, false, "6253a0274a8e625f38a4c806bfe0a221"),
            ("blake2b", 256, 64, 64, 32, true, "81060039e7a734840cc21244a3d55b3a64dfbc60d20a1a3a0606150f92a11a68c071c0fb56c162d4eae1acf98e167a584a848146b3af80e4a3e3a5f87bfc3fb1"),
            ("blake2s", 0, 0, 32, 0, false, "69217a3079908094e11121d042354a7c1f55b6482ca1a51e1b250dfd1ed0eef9"),
            ("blake2s", 3, 0, 32, 0, false, "e8f91c6ef232a041452ab0e149070cdd7dd1769e75b3a5921be37876c45c9900"),
            ("blake2s", 64, 0, 32, 0, false, "56f34e8b96557e90c1f24b52d0c89d51086acf1b00f634cf1dde9233b8eaaa3e"),
            ("blake2s", 65, 0, 20, 0, false, "20eb8eee0c703a44779298f35f92da38f2b4f0bf"),
            ("blake2s", 0, 32, 32, 0, false, "48a8997da407876b3d79c0d92325ad3b89cbb754d86ab71aee047ad345fd2c49"),
            ("blake2s", 300, 5, 16, 16, false, "7af64c20f7ad19a9e0c4f2e961c8266b"),
            ("blake2s", 128, 32, 32, 16, true, "ea85077ae4fb1fd9721808a5fcbf4899d265eebeb33c8ba5ff1874031a5ad39f"),
        ] {
            let mut param = vec![0u8; if name == "blake2b" { 64 } else { 32 }];
            param[..4].copy_from_slice(&[size as u8, key as u8, 1, 1]);
            let at = param.len() / 2;
            param[at..at + extra].copy_from_slice(&counted(extra));
            let got = blake2(name, &param, &counted(key), &counted(n), last_node).unwrap();
            assert_eq!(hex(&got), want, "{name} of {n} bytes");
        }
        assert!(blake2("blake2b", &[0; 64], b"", b"", false).is_none() && blake2("blake2s", &[32; 64], b"", b"", false).is_none());
    }
}
