//! What packages from PyPI import besides the modules plugins usually need:
//! domain names, the regex parser, newer hashes, email writing and small names.
//! Each answer is CPython 3.13's, except where a test says otherwise.

mod common;
use common::*;

use wm_python::interp::Runtime;

/// The value of the script's last line, through `str()`.
fn run(source: &str) -> String {
    let source = source.to_string();
    big_stack(move || {
        let mut py = Runtime::default();
        py.enable_python_stdlib();
        let lines: Vec<&str> = source.trim_end().lines().collect();
        let (body, last) = lines.split_at(lines.len() - 1);
        let wrapped = format!("{}\n__result__ = str({})\n__result__", body.join("\n"), last[0].trim());
        match py.run(&wrapped) {
            Ok(v) => v.as_str().unwrap_or("").to_string(),
            Err(e) => format!("ERROR: {e}"),
        }
    })
}

/// Each script and its answer; every one that differs is listed.
fn check(cases: &[(&str, &str)]) {
    let wrong: Vec<String> = cases
        .iter()
        .filter_map(|(source, want)| {
            let got = run(source);
            (got != *want).then(|| format!("{source}\n  want {want}\n  got  {got}"))
        })
        .collect();
    assert!(wrong.is_empty(), "{} of {} differ:\n{}", wrong.len(), cases.len(), wrong.join("\n"));
}

/// A character here can be several code points (a Bengali letter and its vowel
/// sign), and the codecs have to see each one.
#[test]
fn idna_and_punycode_work_on_code_points() {
    check(&[
        (r##"import codecs
codecs.encode("Bücher.example", "idna").decode()"##, r##"xn--bcher-kva.example"##),
        (r##"import codecs
codecs.encode("বাংলা.com", "idna").decode()"##, r##"xn--54b7fta0cc.com"##),
        (r##"import codecs
codecs.encode("ไทย.คอม", "idna").decode()"##, r##"xn--o3cw4h.xn--42c2d9a"##),
        (r##"import codecs
codecs.encode("مثال.إختبار", "idna").decode()"##, r##"xn--mgbh0fb.xn--kgbechtv"##),
        (r##"import codecs
codecs.encode("例え。テスト", "idna").decode()"##, r##"xn--r8jz45g.xn--zckzah"##),
        (r##"import codecs
codecs.encode("faß.de", "idna").decode()"##, r##"fass.de"##),
        (r##"import codecs
codecs.encode("plain.org.", "idna").decode()"##, r##"plain.org."##),
        (r##"import codecs
codecs.encode("Ⅷ.net", "idna").decode()"##, r##"viii.net"##),
        (r##"import codecs
codecs.decode(codecs.encode("Bücher.example", "idna"), "idna")"##, r##"bücher.example"##),
        (r##"import codecs
codecs.decode(codecs.encode("বাংলা.com", "idna"), "idna")"##, r##"বাংলা.com"##),
        (r##"import codecs
codecs.decode(codecs.encode("ไทย.คอม", "idna"), "idna")"##, r##"ไทย.คอม"##),
        (r##"import codecs
codecs.decode(codecs.encode("مثال.إختبار", "idna"), "idna")"##, r##"مثال.إختبار"##),
        (r##"import codecs
codecs.decode(codecs.encode("例え。テスト", "idna"), "idna")"##, r##"例え.テスト"##),
        (r##"import codecs
codecs.encode("বাংলা", "punycode").decode()"##, r##"54b7fta0cc"##),
        (r##"import codecs
codecs.decode(b"54b7fta0cc", "punycode") == "বাংলা""##, r##"True"##),
        (r##"import encodings.idna
str(encodings.idna.ToUnicode(b"xn--bcher-kva"))+"|"+encodings.idna.ToASCII("bücher").decode()"##, r##"bücher|xn--bcher-kva"##),
        (r##"import unicodedata
[unicodedata.bidirectional(c) for c in ["a", "א", "1", "ا", " ", "\u0300", "\u202a", "\U0010ffff"]]"##, r##"['L', 'R', 'EN', 'AL', 'WS', 'NSM', 'LRE', '']"##),
        (r##"import stringprep
[stringprep.in_table_d1("א"), stringprep.in_table_d2("a"), stringprep.in_table_d1("a")]"##, r##"[True, True, False]"##),
    ]);
}

/// lark measures a pattern with it.
#[test]
fn the_regex_parser_is_cpythons() {
    check(&[
        (r##"import re._parser as p
[int(n) for n in p.parse('a+b?').getwidth()]"##, r##"[1, 18446744073709551616]"##),
        (r##"import re._parser as p
[int(n) for n in p.parse('(?P<name>\\w+)\\s*=\\s*[0-9]{2,5}').getwidth()]"##, r##"[4, 18446744073709551616]"##),
        (r##"import re._parser as p
[int(n) for n in p.parse('(?i:ab|cd)+').getwidth()]"##, r##"[2, 18446744073709551616]"##),
        (r##"import re._parser as p
[int(n) for n in p.parse('(a)(?(1)b|cd)').getwidth()]"##, r##"[2, 3]"##),
        (r##"import re._parser as p
[int(n) for n in p.parse('(?>a+)b').getwidth()]"##, r##"[2, 18446744073709551616]"##),
        (r##"import re._parser as p
repr(p.parse("[a-c]x{2,3}"))"##, r##"[(IN, [(RANGE, (97, 99))]), (MAX_REPEAT, (2, 3, [(LITERAL, 120)]))]"##),
        (r##"import re._constants as c
repr(c.MAX_REPEAT) + str(c.SRE_FLAG_VERBOSE)"##, r##"MAX_REPEAT64"##),
        (r##"from re._constants import *
repr(AT_END) + str(MAXREPEAT)"##, r##"AT_ENDMAXREPEAT"##),
    ]);
}

#[test]
fn hashlib_has_sha3_shake_and_blake2() {
    check(&[
        (r##"import hashlib
hashlib.sha3_224(b"keyboard").hexdigest()"##, r##"65207f84ca0b353e6e78559a87084b77fd55a7cac9536774fce3b0ab"##),
        (r##"import hashlib
hashlib.sha3_256(b"keyboard").hexdigest()"##, r##"f93a3032e8e414b793ffa8c8ba333123991be4bab3e7935096571fd1ee8ddd45"##),
        (r##"import hashlib
hashlib.sha3_384(b"keyboard").hexdigest()"##, r##"2221a1d0400847674c514a4fb2a0522581ef468445ac1f52435e5922262de82e05acb9e687f02ddc88f2660d89a2e1bc"##),
        (r##"import hashlib
hashlib.sha3_512(b"keyboard").hexdigest()"##, r##"c024bbb87b57cffa4c3caedb13eb254ec68b84815c13ce9847306a8c9785e96c769fd450472ffbd50922198102e928aaca198e7e7cb9ca68839f3fc1d30b97f3"##),
        (r##"import hashlib
hashlib.blake2b(b"keyboard").hexdigest()"##, r##"f1ab292f19bd8b0a97c392bb101e86d2bf9b95af15b027b750e55c45ef28fa474367248518183901347edde2830adbef90c5349d9f53cef47fcb28cd8d9f0e03"##),
        (r##"import hashlib
hashlib.blake2s(b"keyboard").hexdigest()"##, r##"50f70210f9333810141d1a74550d4c715ac784b8259e649acb04a8c4c326fa0b"##),
        (r##"import hashlib
hashlib.shake_128(b"keyboard").hexdigest(20)"##, r##"edf19519d03fcd895e17f2f6a2ce4bbabb3071d0"##),
        (r##"import hashlib
hashlib.new("shake_256", b"keyboard").hexdigest(200)"##, r##"83b353b838985e8cafbdb98887421de888d3d3f27cb64fed5d97359864a4e5544269f085f96300a5a7b7640f7a7fdc50a6f5a532a299b5bd31ee73883d3332285a15d2acd6068859c63d6ed6ae952bcf5ef915278bc9155d1f073b68ffb2c14dd27425ef15244126b5ce4d56e2beb6d99ddb00438ff6cbda4cb36daeedddbe52acd9ecdd6fdec517f5a6fa00b5a45d51ea403f13c062fb58e9a2766bbafdc0d810dc3f3cf28c39b5e49465b138edd7fb5a1f24cb998be076254d5cf935b3952139f9fd40bdaad5fa"##),
        (r##"import hashlib
hashlib.blake2b(b"abc", digest_size=20, key=b"k", salt=b"sss", person=b"p" * 16, fanout=2, depth=3, leaf_size=70000, node_offset=2**40 + 5, node_depth=1, inner_size=32, last_node=True).hexdigest()"##, r##"1259bd197f4ba0ee6aaa294074ebb01945740bf6"##),
        (r##"import hashlib
hashlib.blake2s(b"abc", node_offset=2**33 + 1, salt=b"12345678").hexdigest()"##, r##"48ee88a4b70d8da3d751c06d9c9fd1e6a4648421a71097ed421abb6ae71ed066"##),
        (r##"import hashlib
h = hashlib.blake2b(b"one", key=b"k")
c = h.copy()
c.update(b"two")
[h.hexdigest()[:16], c.hexdigest()[:16]]"##, r##"['33b23e3b52043f3c', '9b16270e866d1bf0']"##),
        (r##"import hashlib, io
hashlib.file_digest(io.BytesIO(b"abc"), "sha3_256").hexdigest()"##, r##"3a985da74fe225b2045c172d6bd390bd855f086e3e9d525b46bfe24511431532"##),
    ]);
}

/// A part that ends with a line ending keeps it when the message is read back.
#[test]
fn email_writes_messages_as_cpython_does() {
    check(&[
        (r##"from email.message import Message
import io
m = Message()
m["Name"] = "tidy"
m.set_payload("Hello.\nFrom here on.\n")
from email.generator import Generator
out = io.StringIO()
Generator(out, mangle_from_=False, maxheaderlen=0).flatten(m)
repr(out.getvalue())"##, r##"'Name: tidy\n\nHello.\nFrom here on.\n'"##),
        (r##"from email.message import Message
import io
m = Message()
m["Name"] = "tidy"
m.set_payload("Hello.\nFrom here on.\n")
from email.generator import Generator
out = io.StringIO()
Generator(out).flatten(m, linesep="\r\n")
repr(out.getvalue())"##, r##"'Name: tidy\r\n\r\nHello.\r\n>From here on.\r\n'"##),
        (r##"from email.message import Message
import io
m = Message()
m["Name"] = "tidy"
m.set_payload("Hello.\nFrom here on.\n")
from email.generator import BytesGenerator
out = io.BytesIO()
BytesGenerator(out).flatten(m)
out.getvalue()"##, r##"b'Name: tidy\n\nHello.\n>From here on.\n'"##),
        (r##"from email.mime.text import MIMEText
from email.mime.multipart import MIMEMultipart
import email
m = MIMEMultipart("mixed", boundary="BB")
m.attach(MIMEText("first\n"))
m.attach(MIMEText("second"))
[p.get_payload() for p in email.message_from_string(m.as_string()).get_payload()]"##, r##"['first\n', 'second']"##),
        (r##"from email.mime.text import MIMEText
from email.mime.multipart import MIMEMultipart
import email
m = MIMEMultipart("mixed", boundary="BB")
m.attach(MIMEText("first\n"))
m.attach(MIMEText("second"))
repr(m.as_string().split("\n\n", 1)[1])"##, r##"'--BB\nContent-Type: text/plain; charset="us-ascii"\nMIME-Version: 1.0\nContent-Transfer-Encoding: 7bit\n\nfirst\n\n--BB\nContent-Type: text/plain; charset="us-ascii"\nMIME-Version: 1.0\nContent-Transfer-Encoding: 7bit\n\nsecond\n--BB--\n'"##),
    ]);
}

#[test]
fn small_names_packages_import_are_there() {
    check(&[
        (r##"import types
[types.CellType(5).cell_contents, types.CellType.__name__]"##, r##"[5, 'cell']"##),
        (r##"import types
r = []
try:
    types.CellType().cell_contents
except ValueError as e:
    r.append(str(e))
r"##, r##"['Cell is empty']"##),
        (r##"import types
class A:
    @types.DynamicClassAttribute
    def name(self):
        return "n"
A().name"##, r##"n"##),
        (r##"import enum
class Colour(enum.Enum):
    RED = 1
enum.global_enum(Colour)
[repr(Colour.RED).split(".")[-1], str(Colour.RED)]"##, r##"['RED', 'RED']"##),
        (r##"import enum
list(enum.show_flag_values(13))"##, r##"[1, 4, 8]"##),
        (r##"import ast
[ast.ParamSpec._fields, ast.MatchAs(None, "x").name, issubclass(ast.TypeVar, ast.type_param), isinstance(ast.alias("a", None), ast.alias)]"##, r##"[('name', 'default_value'), 'x', True, True]"##),
        (r##"import io, tempfile
w = tempfile._TemporaryFileWrapper(io.StringIO("a\nb\n"), "x.txt", False)
with w as f:
    lines = list(f)
[lines, w.name]"##, r##"[['a\n', 'b\n'], 'x.txt']"##),
        (r##"import uuid
[uuid._UuidCreate]"##, r##"[None]"##),
        (r##"import sys
[sys.warnoptions, sys.getfilesystemencodeerrors(), "json" in sys.stdlib_module_names, "numpy" in sys.stdlib_module_names, "sys" in sys.builtin_module_names, "__pypy__" in sys.builtin_module_names, callable(sys.excepthook), sys.exception()]"##, r##"[[], 'surrogateescape', True, False, True, False, True, None]"##),
        (r##"import sys
try:
    1 / 0
except ZeroDivisionError as e:
    same = sys.exception() is e
same"##, r##"True"##),
        (r##"import builtins
builtins.__dict__["print"] is print"##, r##"True"##),
        (r##"import unittest, unittest.case
[unittest.case.TestCase is unittest.TestCase, unittest.case.skip is unittest.skip]"##, r##"[True, True]"##),
        (r##"from multiprocessing.managers import BaseManager
class Mine(BaseManager):
    pass
Mine.register("Thing", dict)
["Thing" in Mine._registry, "Thing" in BaseManager._registry, hasattr(Mine, "Thing")]"##, r##"[True, False, True]"##),
    ]);
}

/// Nothing in a plugin can start a process, and a manager runs in one.
#[test]
fn a_manager_cannot_start() {
    for call in ["SyncManager().start()", "BaseManager().connect()", "SyncManager().dict()", "BaseManager().__enter__()"] {
        let source = format!("from multiprocessing.managers import BaseManager, SyncManager\nr = 'ran'\ntry:\n    {call}\nexcept PermissionError as e:\n    r = str(e)\nr");
        assert_eq!(run(&source), "plugins cannot start processes, and a manager runs in one", "{call}");
    }
}
