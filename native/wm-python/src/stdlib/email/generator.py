"""email.generator: messages written out to a file."""

import re
import time

from io import BytesIO, StringIO

__all__ = ["Generator", "DecodedGenerator", "BytesGenerator"]

NL = "\n"
NLCRE = re.compile(r"\r\n|\r|\n")
fcre = re.compile(r"^From ", re.MULTILINE)

_FMT = "[Non-text (%(type)s) part of message omitted, filename %(filename)s]"


class Generator:
    """Writes a message and its parts as text.

    The message lays itself out, as Message.as_string() does, so headers keep
    the lines they have: maxheaderlen is kept and not used.
    """

    def __init__(self, outfp, mangle_from_=None, maxheaderlen=None, *, policy=None):
        if mangle_from_ is None:
            mangle_from_ = True if policy is None else policy.mangle_from_
        self._fp = outfp
        self._mangle_from_ = mangle_from_
        self.maxheaderlen = maxheaderlen
        self.policy = policy

    def write(self, s):
        self._fp.write(s)

    def flatten(self, msg, unixfrom=False, linesep=None):
        policy = msg.policy if self.policy is None else self.policy
        self._NL = policy.linesep if linesep is None else linesep
        if unixfrom:
            self.write((msg.get_unixfrom() or "From nobody " + time.ctime(time.time())) + self._NL)
        self._write(msg)

    def clone(self, fp):
        return self.__class__(fp, self._mangle_from_, None, policy=self.policy)

    def _new_buffer(self):
        return StringIO()

    def _encode(self, s):
        return s

    def _write(self, msg):
        text = msg._flatten(False, "\n")
        head, gap, body = text.partition("\n\n")
        if self._mangle_from_:
            body = fcre.sub(">From ", body)
        self._write_lines(head + gap + body)

    def _write_lines(self, lines):
        # Every line ending becomes the one asked for.
        if not lines:
            return
        lines = NLCRE.split(lines)
        for line in lines[:-1]:
            self.write(line)
            self.write(self._NL)
        if lines[-1]:
            self.write(lines[-1])


class BytesGenerator(Generator):
    """Writes a message and its parts as bytes."""

    def write(self, s):
        try:
            data = s.encode("ascii")
        except UnicodeEncodeError:
            data = s.encode("utf-8")
        self._fp.write(data)

    def _new_buffer(self):
        return BytesIO()

    def _encode(self, s):
        return s.encode("ascii")


class DecodedGenerator(Generator):
    """Writes the text parts of a message, and a line in place of each other part."""

    def __init__(self, outfp, mangle_from_=None, maxheaderlen=None, fmt=None, *, policy=None):
        Generator.__init__(self, outfp, mangle_from_, maxheaderlen, policy=policy)
        self._fmt = _FMT if fmt is None else fmt

    def _write(self, msg):
        head, gap, body = msg._flatten(False, "\n").partition("\n\n")
        self._write_lines(head + gap)
        for part in msg.walk():
            maintype = part.get_content_maintype()
            if maintype == "text":
                print(part.get_payload(decode=False), file=self)
            elif maintype == "multipart":
                pass
            else:
                print(
                    self._fmt
                    % {
                        "type": part.get_content_type(),
                        "maintype": part.get_content_maintype(),
                        "subtype": part.get_content_subtype(),
                        "filename": part.get_filename("[no filename]"),
                        "description": part.get("Content-Description", "[no description]"),
                        "encoding": part.get("Content-Transfer-Encoding", "[no encoding]"),
                    },
                    file=self,
                )
