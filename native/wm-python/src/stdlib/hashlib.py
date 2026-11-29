"""hashlib: md5, sha1, sha2, sha3, shake and blake2."""

import _native

_BLOCK = {
    "md5": 64, "sha1": 64, "sha224": 64, "sha256": 64, "sha384": 128, "sha512": 128,
    "sha3_224": 144, "sha3_256": 136, "sha3_384": 104, "sha3_512": 72, "shake_128": 168, "shake_256": 136,
    "blake2b": 128, "blake2s": 64,
}
_SIZE = {
    "md5": 16, "sha1": 20, "sha224": 28, "sha256": 32, "sha384": 48, "sha512": 64,
    "sha3_224": 28, "sha3_256": 32, "sha3_384": 48, "sha3_512": 64, "shake_128": 0, "shake_256": 0,
    "blake2b": 64, "blake2s": 32,
}

algorithms_available = set(_BLOCK)
algorithms_guaranteed = set(_BLOCK)


class _Hash:
    def __init__(self, name, data=b""):
        if name not in _BLOCK:
            raise ValueError(f"unsupported hash type {name}")
        self.name = name
        self.block_size = _BLOCK[name]
        self.digest_size = _SIZE[name]
        self._data = b""
        if data:
            self.update(data)

    def update(self, data):
        if isinstance(data, str):
            raise TypeError("Strings must be encoded before hashing")
        self._data = self._data + data

    def digest(self):
        return _native.digest(self.name, self._data)

    def hexdigest(self):
        return self.digest().hex()

    def copy(self):
        other = object.__new__(type(self))
        other.__dict__.update(self.__dict__)
        return other


class _Shake(_Hash):
    """A hash as long as it is asked to be."""

    def digest(self, length):
        return _native.shake(self.name, self._data, length)

    def hexdigest(self, length):
        return self.digest(length).hex()


class _Blake2(_Hash):
    def __init__(self, data=b"", /, *, digest_size=None, key=b"", salt=b"", person=b"", fanout=1, depth=1, leaf_size=0,
                 node_offset=0, node_depth=0, inner_size=0, last_node=False, usedforsecurity=True):
        most = self.MAX_DIGEST_SIZE
        if digest_size is None:
            digest_size = most
        if not 1 <= digest_size <= most:
            raise ValueError("digest_size must be between 1 and %d bytes" % most)
        if len(salt) > self.SALT_SIZE:
            raise ValueError("maximum salt length is %d bytes" % self.SALT_SIZE)
        if len(person) > self.PERSON_SIZE:
            raise ValueError("maximum person length is %d bytes" % self.PERSON_SIZE)
        if not 0 <= fanout <= 255:
            raise ValueError("fanout must be between 0 and 255")
        if not 1 <= depth <= 255:
            raise ValueError("depth must be between 1 and 255")
        if not 0 <= leaf_size < 1 << 32:
            raise OverflowError("leaf_size is too large")
        # blake2b's offset takes 8 bytes of its block, blake2s's takes 6.
        offset_size = 8 if most == 64 else 6
        if not 0 <= node_offset < 1 << (8 * offset_size):
            raise OverflowError("node_offset is too large")
        if not 0 <= node_depth <= 255:
            raise ValueError("node_depth must be between 0 and 255")
        if not 0 <= inner_size <= most:
            raise ValueError("inner_size must be between 0 and is %d" % most)
        if len(key) > self.MAX_KEY_SIZE:
            raise ValueError("maximum key length is %d bytes" % self.MAX_KEY_SIZE)
        self._param = (
            bytes([digest_size, len(key), fanout, depth])
            + leaf_size.to_bytes(4, "little")
            + node_offset.to_bytes(offset_size, "little")
            + bytes([node_depth, inner_size])
            + bytes(14 if most == 64 else 0)
            + bytes(salt) + bytes(self.SALT_SIZE - len(salt))
            + bytes(person) + bytes(self.PERSON_SIZE - len(person))
        )
        self._key = bytes(key)
        self._last_node = bool(last_node)
        _Hash.__init__(self, type(self).__name__, data)
        self.digest_size = digest_size

    def digest(self):
        return _native.blake2(self.name, self._param, self._key, self._data, self._last_node)


class blake2b(_Blake2):
    SALT_SIZE = PERSON_SIZE = 16
    MAX_KEY_SIZE = MAX_DIGEST_SIZE = 64


class blake2s(_Blake2):
    SALT_SIZE = PERSON_SIZE = 8
    MAX_KEY_SIZE = MAX_DIGEST_SIZE = 32


def new(name, data=b"", *, usedforsecurity=True):
    name = name.lower()
    if name == "blake2b":
        return blake2b(data)
    if name == "blake2s":
        return blake2s(data)
    if name in ("shake_128", "shake_256"):
        return _Shake(name, data)
    return _Hash(name, data)


def file_digest(fileobj, digest, /, *, _bufsize=2**18):
    """A hash of what is left to read of a file open in binary mode."""
    made = new(digest) if isinstance(digest, str) else digest()
    while True:
        data = fileobj.read(_bufsize)
        if not data:
            return made
        made.update(data)


def md5(data=b"", *, usedforsecurity=True):
    return _Hash("md5", data)


def sha1(data=b"", *, usedforsecurity=True):
    return _Hash("sha1", data)


def sha224(data=b"", *, usedforsecurity=True):
    return _Hash("sha224", data)


def sha256(data=b"", *, usedforsecurity=True):
    return _Hash("sha256", data)


def sha384(data=b"", *, usedforsecurity=True):
    return _Hash("sha384", data)


def sha512(data=b"", *, usedforsecurity=True):
    return _Hash("sha512", data)


def sha3_224(data=b"", *, usedforsecurity=True):
    return _Hash("sha3_224", data)


def sha3_256(data=b"", *, usedforsecurity=True):
    return _Hash("sha3_256", data)


def sha3_384(data=b"", *, usedforsecurity=True):
    return _Hash("sha3_384", data)


def sha3_512(data=b"", *, usedforsecurity=True):
    return _Hash("sha3_512", data)


def shake_128(data=b"", *, usedforsecurity=True):
    return _Shake("shake_128", data)


def shake_256(data=b"", *, usedforsecurity=True):
    return _Shake("shake_256", data)
