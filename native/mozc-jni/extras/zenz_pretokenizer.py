#!/usr/bin/env python3
"""Makes zenz's GGUF load, and stop, on upstream llama.cpp.

zenz (Keita Miwa, CC BY-SA 4.0) names its pre-tokenizer
`gpt2-small-japanese-char`, a name only azooKey's fork of llama.cpp knows
(LLAMA_VOCAB_PRE_TYPE_GPT2_SMALL_JAPANESE_CHAR, which that fork handles in
the same case as LLAMA_VOCAB_PRE_TYPE_GPT2, with the same regex). Upstream
llama.cpp, which the keyboard's libwmllama is built from, refuses the model
with "unknown pre-tokenizer type". This rewrites that header string to
`gpt-2`, upstream's name for the same pre-tokenizer.

The header also names token 2 (`<s>`) as the end of a sequence, but zenz
ends a conversion with token 3 (`</s>`): scored after a finished conversion,
`</s>` takes nearly all the probability and `<s>` almost none, and a greedy
decode that waits for token 2 runs on past the conversion. So
`tokenizer.ggml.eos_token_id` becomes 3, which is what llama.cpp's
end-of-generation check and the keyboard's scorer then read.

Everything else, the weights included, is copied byte for byte:

  python3 zenz_pretokenizer.py zenz-v3.2-xsmall/ggml-model-Q5_K_M.gguf out.gguf
"""

import struct
import sys

KEY = "tokenizer.ggml.pre"
FROM = "gpt2-small-japanese-char"
TO = "gpt-2"
EOS_KEY = "tokenizer.ggml.eos_token_id"
EOS = 3

SCALAR = {0: 1, 1: 1, 2: 2, 3: 2, 4: 4, 5: 4, 6: 4, 7: 1, 10: 8, 11: 8, 12: 8}


def main(src: str, dst: str) -> None:
    data = open(src, "rb").read()
    if data[:4] != b"GGUF":
        sys.exit("not a GGUF")
    version, n_tensors, n_kv = struct.unpack_from("<IQQ", data, 4)
    if version < 3:
        sys.exit(f"GGUF version {version}; this handles 3")
    pos = 24
    alignment = 32
    patched = None
    eos_at = None

    def string(at):
        (n,) = struct.unpack_from("<Q", data, at)
        return data[at + 8:at + 8 + n].decode("utf-8"), at + 8 + n

    def skip(t, at):
        if t == 8:
            return string(at)[1]
        if t == 9:
            et, count = struct.unpack_from("<IQ", data, at)
            at += 12
            for _ in range(count):
                at = skip(et, at)
            return at
        return at + SCALAR[t]

    for _ in range(n_kv):
        start = pos
        key, pos = string(pos)
        (t,) = struct.unpack_from("<I", data, pos)
        pos += 4
        if key == "general.alignment" and t == 4:
            (alignment,) = struct.unpack_from("<I", data, pos)
        if key == KEY and t == 8:
            value, end = string(pos)
            if value != FROM:
                sys.exit(f"{KEY} is {value!r}, not {FROM!r}")
            patched = (pos, end)
        if key == EOS_KEY and t in (4, 5):
            eos_at = pos
        pos = skip(t, pos)
    for _ in range(n_tensors):
        _, pos = string(pos)
        (dims,) = struct.unpack_from("<I", data, pos)
        pos += 4 + 8 * dims + 4 + 8
    if patched is None or eos_at is None:
        sys.exit(f"no {KEY} or {EOS_KEY}")
    header_end = pos
    data_start = (header_end + alignment - 1) // alignment * alignment

    data = data[:eos_at] + struct.pack("<I", EOS) + data[eos_at + 4:]
    a, b = patched
    replacement = struct.pack("<Q", len(TO.encode())) + TO.encode()
    header = data[:a] + replacement + data[b:header_end]
    header += b"\0" * ((-len(header)) % alignment)
    with open(dst, "wb") as out:
        out.write(header)
        out.write(data[data_start:])


if __name__ == "__main__":
    main(*sys.argv[1:3])
