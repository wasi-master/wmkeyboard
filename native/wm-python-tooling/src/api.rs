//! Every name a plugin can reach, with what it is and one paragraph about it:
//! the `wm` and `ui` host API of plugin API 4, the six PyMini modules, the
//! builtins, and the methods of str, list, dict, bytes, set, tuple and match
//! objects. Completion, the API doc strip, hover and diagnostics all read this.
//!
//! The `wm` and `ui` part mirrors §1 of the plugin plan exactly; a test pins it.

use std::collections::HashMap;
use std::sync::OnceLock;

#[derive(Clone, Copy, Debug, PartialEq, Eq)]
pub enum ApiKind {
    /// A namespace: `wm`, `wm.storage`, `math`.
    Module,
    Function,
    /// A method of a value type: `str.upper`.
    Method,
    Constant,
    /// A builtin function or type: `len`, `str`.
    Builtin,
    Exception,
    /// A value type with methods but no name of its own: `Match`.
    Type,
}

impl ApiKind {
    pub fn name(self) -> &'static str {
        match self {
            ApiKind::Module => "module",
            ApiKind::Function => "function",
            ApiKind::Method => "method",
            ApiKind::Constant => "constant",
            ApiKind::Builtin => "builtin",
            ApiKind::Exception => "exception",
            ApiKind::Type => "type",
        }
    }
}

#[derive(Clone, Debug)]
pub struct ApiEntry {
    pub path: &'static str,
    pub kind: ApiKind,
    /// How it is called, `get(key, default=None)`, or None for a namespace or constant.
    pub signature: Option<&'static str>,
    /// The manifest permission it needs: `storage` or `reminders`.
    pub permission: Option<&'static str>,
    pub doc: &'static str,
}

impl ApiEntry {
    pub fn name(&self) -> &'static str {
        self.path.rsplit('.').next().unwrap_or(self.path)
    }

    pub fn parent(&self) -> &'static str {
        match self.path.rfind('.') {
            Some(at) => &self.path[..at],
            None => "",
        }
    }
}

/// One parameter of a `ui` builder.
#[derive(Clone, Debug)]
pub struct UiParam {
    pub name: &'static str,
    pub required: bool,
    /// The literal values it takes, when it takes only a few.
    pub values: &'static [&'static str],
}

#[derive(Clone, Debug)]
pub struct UiShape {
    pub name: &'static str,
    pub params: Vec<UiParam>,
    /// `*children`: widgets for a container, pages for `tabs`.
    pub children: bool,
    /// Whether its first parameter is the id `on_event` hears.
    pub has_id: bool,
    /// The `type` of the dict it returns, or None for `page`.
    pub widget_type: Option<&'static str>,
}

impl UiShape {
    pub fn param(&self, name: &str) -> Option<&UiParam> {
        self.params.iter().find(|p| p.name == name)
    }

    pub fn required(&self) -> usize {
        self.params.iter().filter(|p| p.required).count()
    }
}

pub const API_VERSION: i64 = 4;
pub const EVENT_TYPES: &[&str] = &["click", "toggle", "input_changed", "tab_selected", "date_changed"];
pub const EVENT_FIELDS: &[(&str, &str)] =
    &[("type", "str"), ("id", "str"), ("value", "str, bool, int or None"), ("index", "int")];
pub const LABEL_STYLES: &[&str] = &["title", "body", "caption"];
pub const BUTTON_STYLES: &[&str] = &["primary"];
pub const MAX_TABS: usize = 8;
pub const API_GLOBALS: &[&str] = &["wm", "ui"];
pub const MODULES: &[&str] = &["math", "random", "time", "json", "re", "sys"];

/// Standard library modules written in Python that API 5 plugins can import.
/// Their members are not modelled, so code using them is not checked name by name.
pub const LIBRARY: &[&str] = &[
    "abc", "argparse", "array", "ast", "asyncio", "asyncio.base_events", "asyncio.base_futures", "asyncio.constants",
    "asyncio.coroutines", "asyncio.events", "asyncio.exceptions", "asyncio.format_helpers", "asyncio.futures",
    "asyncio.locks", "asyncio.log", "asyncio.protocols", "asyncio.queues", "asyncio.runners", "asyncio.streams",
    "asyncio.subprocess", "asyncio.taskgroups", "asyncio.tasks", "asyncio.timeouts", "asyncio.transports", "atexit",
    "base64", "binascii", "bisect", "builtins", "calendar", "cmath", "codecs", "collections", "collections.abc",
    "colorsys", "concurrent", "concurrent.futures", "configparser", "contextlib", "contextvars", "copy", "copyreg",
    "cProfile", "csv", "dataclasses", "datetime", "decimal", "difflib", "dis", "email", "email.charset", "email.errors",
    "email.feedparser", "email.generator", "email.header", "email.message", "email.mime", "email.mime.application", "email.mime.audio",
    "email.mime.base", "email.mime.image", "email.mime.message", "email.mime.multipart", "email.mime.nonmultipart",
    "email.mime.text", "email.parser", "email.policy", "email.utils", "encodings", "encodings.aliases",
    "encodings.ascii", "encodings.cp1252", "encodings.idna", "encodings.latin_1", "encodings.punycode", "encodings.raw_unicode_escape",
    "encodings.unicode_escape", "encodings.utf_16", "encodings.utf_32", "encodings.utf_8", "enum", "errno", "fcntl",
    "fnmatch", "fractions", "functools", "gc", "genericpath", "getopt", "getpass", "gettext", "glob", "graphlib",
    "gzip", "hashlib", "heapq", "hmac", "html", "html.entities", "html.parser", "http", "http.client",
    "http.cookiejar", "http.cookies", "http.server", "importlib", "importlib.abc", "importlib.machinery", "importlib.metadata", "importlib.resources",
    "importlib.util", "inspect", "io", "ipaddress", "itertools", "json.decoder", "json.encoder", "json.scanner",
    "keyword", "linecache", "locale", "marshal", "logging", "logging.config", "logging.handlers", "mimetypes", "mmap",
    "multiprocessing", "multiprocessing.managers", "multiprocessing.pool", "netrc", "ntpath", "numbers", "opcode", "operator", "optparse", "os", "os.path",
    "pathlib", "pickle", "pkgutil", "platform", "posixpath", "pprint", "profile", "pstats", "queue", "reprlib", "re._constants", "re._parser", "runpy", "secrets",
    "select", "selectors", "shlex", "shutil", "signal", "site", "socket", "socketserver", "sre_constants", "sre_parse", "ssl", "stat", "statistics",
    "string", "stringprep", "struct", "subprocess", "sysconfig", "tarfile", "tempfile", "textwrap", "_thread",
    "threading", "timeit", "token", "tokenize", "tomllib", "traceback", "types", "typing", "unicodedata", "unittest",
    "unittest.case", "unittest.mock", "urllib", "urllib.parse", "uuid", "warnings", "wave", "weakref", "webbrowser", "wsgiref",
    "wsgiref.handlers", "wsgiref.headers", "wsgiref.simple_server", "wsgiref.types", "wsgiref.util",
    "wsgiref.validate", "xml", "xml.dom", "xml.dom.minidom", "xml.dom.pulldom", "xml.etree", "xml.etree.ElementPath",
    "xml.etree.ElementTree", "xml.parsers", "xml.parsers.expat", "xml.sax", "xml.sax.handler", "xml.sax.saxutils",
    "xml.sax.xmlreader", "zipfile", "zipimport", "zlib", "zoneinfo",
];
pub const CONTRACT: &[&str] = &["render", "on_event", "transform"];

/// The value types whose methods are listed, in the order a guess prefers them.
pub const VALUE_TYPES: &[&str] = &["str", "list", "dict", "bytes", "set", "tuple", "Match", "Pattern"];

/// Exception names PyMini raises or matches, usable in `except` and `raise`.
pub const EXCEPTIONS: &[&str] = &[
    "Exception", "ValueError", "TypeError", "KeyError", "IndexError", "NameError", "ZeroDivisionError",
    "AttributeError", "RuntimeError", "StopIteration", "LookupError", "ArithmeticError", "OverflowError",
    "ImportError", "AssertionError", "NotImplementedError", "UnicodeError", "UnicodeDecodeError", "OSError",
    "PermissionError", "TimeoutError", "ConnectionError", "FileNotFoundError", "UnboundLocalError", "GeneratorExit",
    "BaseException", "SystemExit", "KeyboardInterrupt", "RecursionError", "ModuleNotFoundError", "UnicodeEncodeError",
    "EOFError", "FloatingPointError", "SyntaxError", "IndentationError", "FileExistsError", "IsADirectoryError",
    "NotADirectoryError", "BlockingIOError", "ConnectionRefusedError", "ConnectionResetError", "ConnectionAbortedError",
    "BrokenPipeError", "StopAsyncIteration", "Warning", "UserWarning", "DeprecationWarning", "PendingDeprecationWarning", "RuntimeWarning",
    "SyntaxWarning", "FutureWarning", "ImportWarning", "UnicodeWarning", "BytesWarning", "ResourceWarning",
    "ChildProcessError", "InterruptedError", "ProcessLookupError", "BufferError", "MemoryError", "ReferenceError",
    "SystemError", "PythonFinalizationError", "TabError", "UnicodeTranslateError", "EncodingWarning",
    "BaseExceptionGroup", "ExceptionGroup",
];

/// Builtins taken out because they reach outside the script.
/// They are there to call, and refuse: open() raises PermissionError, input() EOFError.
pub const REMOVED_BUILTINS: &[&str] = &["open", "input", "breakpoint", "exit", "quit", "help"];

/// Builtins Python has and plugins do not: the interactive interpreter's notices.
pub const MISSING_BUILTINS: &[&str] = &["copyright", "credits", "license"];

/// `wm` members that do not exist and never will: plugins have no way to read
/// typed text or reach the file system. (The network, the clipboard and the
/// field are API 5 modules: see [WM_PACKAGE].)
pub const NEVER: &[&str] = &[
    "text", "net", "network", "insert", "type", "input", "contacts", "fs", "exec", "keys", "send", "fetch",
    "request",
];

/// The modules of the API 5 `wm` package (`from wm import plugin, ui, http`).
/// Their members are not modelled here, so code using them is not checked
/// name by name; the interpreter and the host check them when they run.
pub const WM_PACKAGE: &[&str] = &[
    "plugin", "ui", "http", "ai", "field", "clipboard", "location", "files", "sensors", "scan", "device", "share",
    "notify", "secrets", "reminders", "storage", "log", "timestamp", "i18n", "_", "gettext", "ngettext", "calendar",
    "todo",
    "keyboard",
    "clock", "zone_offset",
];

/// Names that do not exist here but have a counterpart that does.
pub const USE_INSTEAD: &[(&str, &str)] = &[
    ("wm.json", "json"),
    ("wm.json.decode", "json.loads"),
    ("wm.json.encode", "json.dumps"),
    ("json.decode", "json.loads"),
    ("json.encode", "json.dumps"),
    ("json.parse", "json.loads"),
    ("json.stringify", "json.dumps"),
    ("json.load", "json.loads"),
    ("json.dump", "json.dumps"),
    ("wm.print", "print"),
    ("wm.time", "time.time"),
];

pub struct Model {
    pub entries: Vec<ApiEntry>,
    by_path: HashMap<&'static str, usize>,
    by_parent: HashMap<&'static str, Vec<usize>>,
    pub ui: Vec<UiShape>,
}

impl Model {
    pub fn find(&self, path: &str) -> Option<&ApiEntry> {
        self.by_path.get(path).map(|i| &self.entries[*i])
    }

    /// The names directly inside [parent]; the global names for an empty one.
    pub fn children(&self, parent: &str) -> Vec<&ApiEntry> {
        self.by_parent.get(parent).map(|v| v.iter().map(|i| &self.entries[*i]).collect()).unwrap_or_default()
    }

    pub fn ui_shape(&self, name: &str) -> Option<&UiShape> {
        self.ui.iter().find(|s| s.name == name)
    }
}

pub fn model() -> &'static Model {
    static MODEL: OnceLock<Model> = OnceLock::new();
    MODEL.get_or_init(build)
}

pub fn is_builtin(name: &str) -> bool {
    model().find(name).is_some_and(|e| matches!(e.kind, ApiKind::Builtin | ApiKind::Exception) || (e.kind == ApiKind::Constant && !e.path.contains('.')))
}

/// The model path an import names; `from wm import plugin` is the API 5 package's `wm5.plugin`.
pub fn import_path(module: &str, member: Option<&str>) -> String {
    crate::package::import_path(module, member, |p| model().find(p).is_some())
}

pub fn use_instead(path: &str) -> Option<&'static str> {
    USE_INSTEAD.iter().find(|(from, _)| *from == path).map(|(_, to)| *to)
}

fn ui_shapes() -> Vec<UiShape> {
    let p = |name: &'static str, required: bool, values: &'static [&'static str]| UiParam { name, required, values };
    vec![
        UiShape { name: "column", params: vec![], children: true, has_id: false, widget_type: Some("column") },
        UiShape { name: "row", params: vec![], children: true, has_id: false, widget_type: Some("row") },
        UiShape {
            name: "label",
            params: vec![p("text", true, &[]), p("style", false, LABEL_STYLES)],
            children: false,
            has_id: false,
            widget_type: Some("label"),
        },
        UiShape {
            name: "output",
            params: vec![
                p("text", true, &[]),
                p("id", false, &[]),
                p("mono", false, &[]),
                p("insertable", false, &[]),
                p("copyable", false, &[]),
            ],
            children: false,
            has_id: false,
            widget_type: Some("output"),
        },
        UiShape {
            name: "button",
            params: vec![p("id", true, &[]), p("text", true, &[]), p("style", false, BUTTON_STYLES), p("enabled", false, &[])],
            children: false,
            has_id: true,
            widget_type: Some("button"),
        },
        UiShape {
            name: "toggle",
            params: vec![p("id", true, &[]), p("label", true, &[]), p("checked", false, &[])],
            children: false,
            has_id: true,
            widget_type: Some("toggle"),
        },
        UiShape {
            name: "input",
            params: vec![p("id", true, &[]), p("label", false, &[]), p("placeholder", false, &[])],
            children: false,
            has_id: true,
            widget_type: Some("input"),
        },
        UiShape {
            name: "date",
            params: vec![
                p("id", true, &[]),
                p("label", false, &[]),
                p("value", false, &[]),
                p("time", false, &[]),
                p("step", false, &[]),
            ],
            children: false,
            has_id: true,
            widget_type: Some("date"),
        },
        UiShape { name: "spacer", params: vec![p("height", false, &[])], children: false, has_id: false, widget_type: Some("spacer") },
        UiShape { name: "divider", params: vec![], children: false, has_id: false, widget_type: Some("divider") },
        UiShape { name: "progress", params: vec![], children: false, has_id: false, widget_type: Some("progress") },
        UiShape { name: "tabs", params: vec![p("id", true, &[])], children: true, has_id: true, widget_type: Some("tabs") },
        UiShape { name: "page", params: vec![p("title", true, &[])], children: true, has_id: false, widget_type: None },
    ]
}

fn build() -> Model {
    let mut entries: Vec<ApiEntry> = Vec::new();
    let mut add = |path: &'static str, kind: ApiKind, signature: Option<&'static str>, permission: Option<&'static str>, doc: &'static str| {
        entries.push(ApiEntry { path, kind, signature, permission, doc });
    };
    use ApiKind::*;

    // ---- wm ---------------------------------------------------------------
    add("wm", Module, None, None, "The host API, there in every plugin without an import: log, plugin_id, ui.set_input, timestamp and, with their permissions, storage and reminders. API 5 plugins import from it instead: from wm import plugin, ui, http.");
    add("wm.api_version", Constant, None, None, "The plugin API level this keyboard runs: 4.");
    add("wm.plugin_id", Constant, None, None, "The id from your plugin.json.");
    add("wm.plugin_version", Constant, None, None, "The pluginVersion from your plugin.json.");
    add("wm.log", Function, Some("log(*values)"), None, "Writes the values, separated by spaces, as one line of your plugin's log, readable in Settings and in the editor's console. print() writes to the same log. Lines are cut at 512 characters.");
    add("wm.timestamp", Function, Some("timestamp(year, month, day, hour=12, minute=0, second=0)"), None, "Seconds since the epoch for a moment in the phone's time zone. A field past its range rolls over, so day=32 is in the next month. Use it for wm.reminders.set and ui.date values.");
    add("wm.ui", Module, None, None, "Writes to your own widgets while the panel is open.");
    add("wm.ui.set_input", Function, Some("set_input(id, text)"), None, "Puts text in your ui.input box id, after your handler returns. Panel only; up to 8 KB.");
    add("wm.storage", Module, None, Some("storage"), "Strings saved on this device for your plugin, kept across sessions and deleted on uninstall. Only there when plugin.json declares the storage permission.");
    add("wm.storage.get", Function, Some("get(key, default=None)"), Some("storage"), "The string saved under key, or default when there is none.");
    add("wm.storage.set", Function, Some("set(key, value)"), Some("storage"), "Saves the string value under key. Raises ValueError when over the quota: 128 keys, 64 characters a key, 8 KB a value, 64 KB in all.");
    add("wm.storage.remove", Function, Some("remove(key)"), Some("storage"), "Deletes key, if it is there.");
    add("wm.storage.keys", Function, Some("keys()"), Some("storage"), "A list of every saved key.");
    add("wm.reminders", Module, None, Some("reminders"), "Notifications the app shows at a time you set, titled with your plugin's name. Nothing of yours runs then. Only there when plugin.json declares the reminders permission.");
    add("wm.reminders.set", Function, Some("set(id, seconds, text)"), Some("reminders"), "Shows text at seconds (as time.time() or wm.timestamp() give), setting or replacing the reminder id. Raises ValueError for a time already past, empty text, or more than 64 reminders. Text up to 200 characters.");
    add("wm.reminders.cancel", Function, Some("cancel(id)"), Some("reminders"), "Cancels the reminder id. Returns True when there was one.");
    add("wm.reminders.list", Function, Some("list()"), Some("reminders"), "Every reminder not shown yet, soonest first, as dicts with id, time and text.");

    // ---- ui ---------------------------------------------------------------
    add("ui", Module, None, None, "Builds the widgets render() returns. Each builder returns a plain dict, so a dict you write yourself works too.");
    add("ui.column", Function, Some("column(*children)"), None, "Widgets stacked top to bottom. Takes the widgets as arguments, or one list of them.");
    add("ui.row", Function, Some("row(*children)"), None, "Widgets side by side, sharing the width equally. Takes the widgets as arguments, or one list of them.");
    add("ui.label", Function, Some("label(text, style=None)"), None, "Text. style is \"title\", \"body\" or \"caption\"; body when not given.");
    add("ui.output", Function, Some("output(text, id=None, mono=False, insertable=True, copyable=True)"), None, "A result, with the keyboard's own Insert and Copy buttons under it. Insert is the only way your result reaches the user's text. mono draws it monospaced.");
    add("ui.button", Function, Some("button(id, text, style=None, enabled=True)"), None, "A button. on_event hears {\"type\": \"click\", \"id\": id}. style=\"primary\" highlights it; enabled=False greys it out.");
    add("ui.toggle", Function, Some("toggle(id, label, checked=False)"), None, "A switch. on_event hears {\"type\": \"toggle\", \"id\": id, \"value\": True or False}.");
    add("ui.input", Function, Some("input(id, label=None, placeholder=None)"), None, "A text box the keyboard owns. on_event hears {\"type\": \"input_changed\", \"id\": id, \"value\": text} after each change. Write to it with wm.ui.set_input.");
    add("ui.date", Function, Some("date(id, label=None, value=None, time=False, step=15)"), None, "A date picked with the keyboard's own buttons. value is seconds, or None for none yet. time=True picks a time of day too, step minutes at a time. on_event hears {\"type\": \"date_changed\", \"id\": id, \"value\": seconds or None}.");
    add("ui.spacer", Function, Some("spacer(height=8)"), None, "Empty space, height from 0 to 64.");
    add("ui.divider", Function, Some("divider()"), None, "A line across the panel.");
    add("ui.progress", Function, Some("progress()"), None, "An indeterminate bar that shows something is happening.");
    add("ui.tabs", Function, Some("tabs(id, *pages)"), None, "A tab strip of ui.page pages, top level only, up to 8. on_event hears {\"type\": \"tab_selected\", \"id\": id, \"index\": n}, counting from 0.");
    add("ui.page", Function, Some("page(title, *children)"), None, "One page of ui.tabs: its title, then its widgets.");

    // ---- builtins ---------------------------------------------------------
    add("print", Builtin, Some("print(*values, sep=\" \", end=\"\\n\")"), None, "Writes the values, separated by sep, as one line of the plugin log, the same log wm.log writes. With an end other than a line break, the next print carries on the same line.");
    add("len", Builtin, Some("len(value)"), None, "How many items a list, tuple, dict or set holds, or how many characters a string has. Characters are what a person sees, so an emoji or a conjunct counts once.");
    add("str", Builtin, Some("str(value=\"\", encoding=None)"), None, "value as text. With an encoding, bytes decoded: str(data, \"utf-8\").");
    add("repr", Builtin, Some("repr(value)"), None, "value as Python would write it: strings in quotes.");
    add("ascii", Builtin, Some("ascii(value)"), None, "repr(value) with every character past ASCII written as an escape: ascii(\"é\") gives '\\xe9'.");
    add("int", Builtin, Some("int(value=0, base=10)"), None, "value as a whole number. Text may have _ between digits and digits of any script; \"3.5\" reads as 3. A base reads text in base 2 to 36, and base 0 reads a 0x, 0o or 0b prefix.");
    add("float", Builtin, Some("float(value=0.0)"), None, "value as a floating-point number.");
    add("complex", Builtin, Some("complex(real=0, imag=0)"), None, "A complex number: complex(1, 2) is (1+2j), as is 1 + 2j. Text reads too: complex(\"1+2j\"). Its parts are .real and .imag; cmath has its functions.");
    add("bool", Builtin, Some("bool(value=False)"), None, "Whether value is true: not zero, not empty, not None.");
    add("bytes", Builtin, Some("bytes(values)"), None, "Bytes from a list of numbers from 0 to 255. str.encode() gives the UTF-8 bytes of text, and bytes.fromhex() reads hex.");
    add("bytearray", Builtin, Some("bytearray(values=b\"\")"), None, "Bytes you can change: b[0] = 65, append, extend, pop. Takes bytes, a list of numbers from 0 to 255, a length, or text and an encoding.");
    add("frozenset", Builtin, Some("frozenset(values=())"), None, "A set that cannot change, so it can be a dict key or a member of another set.");
    add("slice", Builtin, Some("slice(start, stop, step=None)"), None, "What items[1:3] uses: slice(1, 3) picks the same items, and an object's __getitem__ receives one for obj[1:3].");
    add("abs", Builtin, Some("abs(x)"), None, "The absolute value of x.");
    add("round", Builtin, Some("round(x, ndigits=None)"), None, "x rounded to the nearest whole number, an int; with ndigits, to that many decimals, a float. Halves round to even.");
    add("min", Builtin, Some("min(*values, key=None, default=None)"), None, "The smallest of the values, or of one list of them. key picks what to compare; default is returned for an empty list.");
    add("max", Builtin, Some("max(*values, key=None, default=None)"), None, "The largest of the values, or of one list of them. key picks what to compare; default is returned for an empty list.");
    add("sum", Builtin, Some("sum(values, start=0)"), None, "start plus every item of values.");
    add("range", Builtin, Some("range(start, stop, step=1)"), None, "The whole numbers from start up to but not including stop, made one at a time as a loop takes them. range(n) counts from 0. len, in and indexing work without making them.");
    add("sorted", Builtin, Some("sorted(values, key=None, reverse=False)"), None, "A new sorted list of the items. key picks what to sort by. The sort is stable: items that compare equal keep their order, reverse=True too.");
    add("reversed", Builtin, Some("reversed(values)"), None, "An iterator over the items in reverse order.");
    add("list", Builtin, Some("list(values=())"), None, "A new list of the items of values, or an empty list.");
    add("dict", Builtin, Some("dict(pairs=(), **values)"), None, "A new dict, empty, copied from another dict, or built from (key, value) pairs, with key=value arguments on top.");
    add("set", Builtin, Some("set(values=())"), None, "A new set of the items of values, each once.");
    add("tuple", Builtin, Some("tuple(values=())"), None, "A new tuple of the items of values.");
    add("enumerate", Builtin, Some("enumerate(values, start=0)"), None, "(index, item) pairs: for i, item in enumerate(items).");
    add("zip", Builtin, Some("zip(*lists, strict=False)"), None, "Tuples of the items at the same position in each list, as long as the shortest. An endless iterator such as itertools.count() gives only as many as the others have.");
    add("ord", Builtin, Some("ord(character)"), None, "The code point of a one-code-point character.");
    add("chr", Builtin, Some("chr(code)"), None, "The character with that code point.");
    add("any", Builtin, Some("any(values)"), None, "Whether any item is true.");
    add("all", Builtin, Some("all(values)"), None, "Whether every item is true.");
    add("type", Builtin, Some("type(value)"), None, "The type of value: type(1) is int, and type(x).__name__ is its name as text. type(name, bases, namespace) makes a new class.");
    add("map", Builtin, Some("map(function, *lists)"), None, "An iterator of function applied to each item, one at a time. list(map(...)) makes the list.");
    add("filter", Builtin, Some("filter(function, values)"), None, "An iterator of the items function returns true for. With None, the true items.");
    add("divmod", Builtin, Some("divmod(a, b)"), None, "(a // b, a % b).");
    add("pow", Builtin, Some("pow(base, exp, mod=None)"), None, "base to the power exp, and modulo mod when given.");
    add("hex", Builtin, Some("hex(x)"), None, "A whole number as hexadecimal text: \"0xff\".");
    add("bin", Builtin, Some("bin(x)"), None, "A whole number as binary text: \"0b101\".");
    add("oct", Builtin, Some("oct(x)"), None, "A whole number as octal text: \"0o17\".");
    add("format", Builtin, Some("format(value, spec=\"\")"), None, "value formatted with a format spec, as in f\"{value:spec}\".");
    add("isinstance", Builtin, Some("isinstance(value, types)"), None, "Whether value is of a type: str, int, float, bool, list, tuple, dict or set, or one of a tuple of them.");
    add("callable", Builtin, Some("callable(value)"), None, "Whether value can be called.");
    add("getattr", Builtin, Some("getattr(obj, name, default)"), None, "The attribute called name, or default when there is none.");
    add("setattr", Builtin, Some("setattr(obj, name, value)"), None, "Sets the attribute called name, as obj.name = value does.");
    add("hasattr", Builtin, Some("hasattr(obj, name)"), None, "Whether obj has an attribute called name.");
    add("delattr", Builtin, Some("delattr(obj, name)"), None, "Removes the attribute called name.");
    add("vars", Builtin, Some("vars(obj)"), None, "An object's attributes as a dict.");
    add("iter", Builtin, Some("iter(values)"), None, "An iterator over values, which next() takes items from.");
    add("next", Builtin, Some("next(iterator, default)"), None, "The next item, or default when there is none left; without a default, StopIteration.");
    add("aiter", Builtin, Some("aiter(async_iterable)"), None, "An async iterator over async_iterable, which anext() takes items from.");
    add("anext", Builtin, Some("anext(async_iterator, default)"), None, "Awaited, the next item, or default when there is none left; without a default, StopAsyncIteration.");
    add("memoryview", Builtin, Some("memoryview(data)"), None, "A view of bytes or a bytearray that indexes and slices like them: memoryview(b\"ab\")[0] is 97.");
    add("__import__", Builtin, Some("__import__(name, globals=None, locals=None, fromlist=(), level=0)"), None, "The module the import statement would load: the top package, or the named module itself when fromlist is given.");
    add("property", Builtin, Some("property(fget, fset=None)"), None, "A computed attribute. Usually written as @property above a method, and @name.setter for the setter.");
    add("staticmethod", Builtin, Some("staticmethod(function)"), None, "A method that takes neither self nor the class. Usually written as @staticmethod.");
    add("classmethod", Builtin, Some("classmethod(function)"), None, "A method that takes the class as its first argument. Usually written as @classmethod.");
    add("super", Builtin, Some("super()"), None, "Inside a method, the class above this one: super().__init__(...).");
    add("object", Builtin, Some("object()"), None, "The plainest object, often a unique sentinel value.");
    add("issubclass", Builtin, Some("issubclass(cls, classinfo)"), None, "Whether a class is classinfo or descends from it.");
    add("id", Builtin, Some("id(value)"), None, "A number that is the same for the same object and different for another one alive at the same time.");
    add("hash", Builtin, Some("hash(value)"), None, "The hash of a value that can be a dict key.");
    add("eval", Builtin, Some("eval(source, globals=None, locals=None)"), None, "The value of one Python expression written as text, run in the plugin's own interpreter: eval(\"2 * x\") reads x where it is called.");
    add("compile", Builtin, Some("compile(source, filename, mode)"), None, "source checked to be Python, kept for eval() (mode \"eval\") or exec() (\"exec\") to run. A SyntaxError if it does not parse.");
    add("__debug__", Constant, None, None, "True: assert statements are checked.");
    add("exec", Builtin, Some("exec(source, globals=None, locals=None)"), None, "Runs Python statements written as text in the plugin's own interpreter. Names they assign land in globals, a dict, when one is given.");
    add("globals", Builtin, Some("globals()"), None, "The module's names and their values, as a dict.");
    add("locals", Builtin, Some("locals()"), None, "The names of the function it is called in and their values, as a dict.");
    add("dir", Builtin, Some("dir(obj=None)"), None, "The sorted names of obj's attributes; with no argument, the names defined where it is called.");
    add("Ellipsis", Constant, None, None, "The value written ..., often a placeholder: def todo(): ...");
    add("NotImplemented", Constant, None, None, "Returned by an operator method such as __eq__ to say it does not handle the other operand.");
    add("Exception", Exception, Some("Exception(message)"), None, "The base of every error. except Exception catches them all.");
    add("ValueError", Exception, Some("ValueError(message)"), None, "A value of the right type but the wrong content. wm.storage.set and wm.reminders.set raise it.");
    add("TypeError", Exception, Some("TypeError(message)"), None, "A value of the wrong type.");
    add("KeyError", Exception, Some("KeyError(message)"), None, "A dict has no such key.");
    add("IndexError", Exception, Some("IndexError(message)"), None, "A position past the end of a list or string.");
    add("NameError", Exception, Some("NameError(message)"), None, "A name nothing defines.");
    add("ZeroDivisionError", Exception, Some("ZeroDivisionError(message)"), None, "Division or modulo by zero.");
    add("AttributeError", Exception, Some("AttributeError(message)"), None, "A value has no such attribute or method.");
    add("RuntimeError", Exception, Some("RuntimeError(message)"), None, "Any other error.");
    add("StopIteration", Exception, Some("StopIteration(message)"), None, "Raised to stop an iteration.");
    add("LookupError", Exception, None, None, "Catches KeyError and IndexError in an except clause.");
    add("ArithmeticError", Exception, None, None, "Catches ZeroDivisionError in an except clause.");
    add("OverflowError", Exception, None, None, "A number too large to convert. Catch it in an except clause.");
    add("ImportError", Exception, None, None, "A module that is not there. Catch it in an except clause.");
    add("AssertionError", Exception, Some("AssertionError(message)"), None, "An assert statement whose test was false.");
    add("NotImplementedError", Exception, Some("NotImplementedError(message)"), None, "A method a subclass should have written.");
    add("UnicodeError", Exception, Some("UnicodeError(message)"), None, "Text that could not be encoded or decoded.");
    add("UnicodeDecodeError", Exception, Some("UnicodeDecodeError(message)"), None, "Bytes that are not valid in the encoding asked for.");
    add("OSError", Exception, Some("OSError(message)"), None, "Catches PermissionError, TimeoutError and ConnectionError.");
    add("PermissionError", Exception, Some("PermissionError(message)"), None, "Something the plugin has not been allowed to do, or not here: a field the user is typing a password in.");
    add("TimeoutError", Exception, Some("TimeoutError(message)"), None, "A request that took too long.");
    add("ConnectionError", Exception, Some("ConnectionError(message)"), None, "A request that could not reach its server.");
    add("FileNotFoundError", Exception, Some("FileNotFoundError(message)"), None, "A file that is not there.");
    for (name, doc) in [
        ("BaseException", "The base of every exception, SystemExit and KeyboardInterrupt included. except Exception leaves those two out."),
        ("UnboundLocalError", "A local variable read before the function assigns it. A NameError."),
        ("GeneratorExit", "Raised inside a generator when its close() is called."),
        ("SystemExit", "What sys.exit() raises."),
        ("KeyboardInterrupt", "An interruption from outside. Plugins never see one; it is here for code that catches it."),
        ("RecursionError", "Calls nested past the recursion limit, 1,000 deep. A RuntimeError."),
        ("ModuleNotFoundError", "An import of a module that is not there. An ImportError; its name is the module's."),
        ("BaseExceptionGroup", "Several exceptions raised together, in .exceptions. split() and subgroup() pick it apart; except* is not there."),
        ("ExceptionGroup", "A BaseExceptionGroup of Exceptions only, which except Exception catches."),
        ("UnicodeEncodeError", "Text that cannot be written in the encoding asked for."),
        ("EOFError", "Input ended before it was expected to."),
        ("FloatingPointError", "A failed floating-point operation. An ArithmeticError."),
        ("SyntaxError", "Code that is not valid Python, from eval, exec or an import."),
        ("IndentationError", "Code indented wrongly. A SyntaxError."),
        ("FileExistsError", "A file that is already there. An OSError."),
        ("IsADirectoryError", "A folder where a file was expected. An OSError."),
        ("NotADirectoryError", "A file where a folder was expected. An OSError."),
        ("BlockingIOError", "An operation that would have had to wait. An OSError."),
        ("ConnectionRefusedError", "A server that refused the connection. A ConnectionError."),
        ("ConnectionResetError", "A connection the server closed. A ConnectionError."),
        ("ConnectionAbortedError", "A connection given up on. A ConnectionError."),
        ("BrokenPipeError", "Writing to a connection already closed. A ConnectionError."),
        ("ChildProcessError", "A failed operation on a child process. An OSError."),
        ("InterruptedError", "A system call interrupted by a signal. An OSError."),
        ("ProcessLookupError", "A process that does not exist. An OSError."),
        ("BufferError", "A buffer operation that cannot be done."),
        ("MemoryError", "An operation that ran out of memory."),
        ("ReferenceError", "A weak reference used after its object went away."),
        ("SystemError", "An internal error in the interpreter."),
        ("PythonFinalizationError", "An operation not allowed while the interpreter shuts down. A RuntimeError."),
        ("TabError", "Tabs and spaces mixed in indentation. An IndentationError."),
        ("UnicodeTranslateError", "A failed str.translate in a codec. A UnicodeError."),
        ("Warning", "The base of the warnings warnings.warn() issues."),
        ("UserWarning", "The warning warnings.warn() issues when given no category."),
        ("DeprecationWarning", "Something that will go away. Not shown unless a filter asks for it."),
        ("PendingDeprecationWarning", "Something that will go away later. Not shown unless a filter asks for it."),
        ("RuntimeWarning", "Doubtful behaviour while running."),
        ("SyntaxWarning", "Doubtful syntax."),
        ("FutureWarning", "Behaviour that will change."),
        ("ImportWarning", "Doubtful imports. Not shown unless a filter asks for it."),
        ("UnicodeWarning", "Doubtful text handling."),
        ("BytesWarning", "Doubtful handling of bytes."),
        ("ResourceWarning", "A resource left open. Not shown unless a filter asks for it."),
        ("EncodingWarning", "Text opened without naming its encoding."),
    ] {
        add(leak(name.to_string()), Exception, Some(leak(format!("{name}(message)"))), None, doc);
    }

    // ---- modules ----------------------------------------------------------
    add("math", Module, None, None, "Mathematical functions and constants. import math.");
    for (name, sig, doc) in [
        ("sqrt", "sqrt(x)", "The square root of x."),
        ("floor", "floor(x)", "The largest whole number not greater than x, an int."),
        ("ceil", "ceil(x)", "The smallest whole number not less than x, an int."),
        ("trunc", "trunc(x)", "x with its fraction dropped, an int."),
        ("fabs", "fabs(x)", "The absolute value of x, a float."),
        ("pow", "pow(x, y)", "x to the power y, a float."),
        ("exp", "exp(x)", "e to the power x."),
        ("log", "log(x, base=e)", "The logarithm of x, natural or in base."),
        ("log2", "log2(x)", "The base-2 logarithm of x."),
        ("log10", "log10(x)", "The base-10 logarithm of x."),
        ("sin", "sin(x)", "The sine of x radians."),
        ("cos", "cos(x)", "The cosine of x radians."),
        ("tan", "tan(x)", "The tangent of x radians."),
        ("asin", "asin(x)", "The arc sine of x, in radians."),
        ("acos", "acos(x)", "The arc cosine of x, in radians."),
        ("atan", "atan(x)", "The arc tangent of x, in radians."),
        ("atan2", "atan2(y, x)", "The arc tangent of y / x, in radians, in the right quadrant."),
        ("degrees", "degrees(x)", "x radians in degrees."),
        ("radians", "radians(x)", "x degrees in radians."),
        ("hypot", "hypot(*xs)", "The length of a vector: the square root of the sum of squares."),
        ("gcd", "gcd(*xs)", "The greatest common divisor."),
        ("lcm", "lcm(*xs)", "The least common multiple."),
        ("factorial", "factorial(n)", "n!, an int of any size."),
        ("isnan", "isnan(x)", "Whether x is not a number."),
        ("isinf", "isinf(x)", "Whether x is infinite."),
        ("isfinite", "isfinite(x)", "Whether x is neither infinite nor not a number."),
        ("copysign", "copysign(x, y)", "x with the sign of y."),
        ("fmod", "fmod(x, y)", "The remainder of x / y, with the sign of x."),
        ("comb", "comb(n, k)", "How many ways to choose k of n."),
        ("perm", "perm(n, k=None)", "How many ways to arrange k of n in order."),
        ("prod", "prod(values, *, start=1)", "The product of the items, times start."),
        ("isclose", "isclose(a, b, rel_tol=1e-09, abs_tol=0.0)", "Whether a and b are equal within a tolerance: isclose(0.1 + 0.2, 0.3) is True."),
        ("isqrt", "isqrt(n)", "The whole-number square root: the largest r with r * r <= n."),
        ("fsum", "fsum(values)", "The sum of floats without the rounding a plain sum gathers."),
        ("dist", "dist(p, q)", "The distance between two points given as lists of coordinates."),
        ("sinh", "sinh(x)", "The hyperbolic sine of x."),
        ("cosh", "cosh(x)", "The hyperbolic cosine of x."),
        ("tanh", "tanh(x)", "The hyperbolic tangent of x."),
        ("asinh", "asinh(x)", "The inverse hyperbolic sine of x."),
        ("acosh", "acosh(x)", "The inverse hyperbolic cosine of x."),
        ("atanh", "atanh(x)", "The inverse hyperbolic tangent of x."),
        ("log1p", "log1p(x)", "The natural logarithm of 1 + x, exact for small x."),
        ("expm1", "expm1(x)", "e to the power x, minus 1, exact for small x."),
        ("modf", "modf(x)", "(fraction, whole part) of x, both floats."),
        ("cbrt", "cbrt(x)", "The cube root of x."),
        ("exp2", "exp2(x)", "2 to the power x."),
        ("remainder", "remainder(x, y)", "x minus the multiple of y nearest to it."),
        ("ldexp", "ldexp(x, i)", "x times 2 to the power i."),
        ("frexp", "frexp(x)", "(mantissa, exponent) with x = mantissa * 2 ** exponent."),
        ("erf", "erf(x)", "The error function at x."),
        ("erfc", "erfc(x)", "1 - erf(x), exact where erf(x) is near 1."),
        ("gamma", "gamma(x)", "The gamma function at x: gamma(n) is (n - 1)! for whole n."),
        ("lgamma", "lgamma(x)", "The natural logarithm of abs(gamma(x))."),
        ("nextafter", "nextafter(x, y, *, steps=None)", "The next float after x towards y, or the one steps floats along."),
        ("ulp", "ulp(x)", "The gap between abs(x) and the next float away from zero."),
        ("fma", "fma(x, y, z)", "x * y + z, rounded once."),
        ("sumprod", "sumprod(p, q)", "The sum of the products of matching items of p and q, with little rounding."),
    ] {
        add(leak(format!("math.{name}")), Function, Some(leak(sig.to_string())), None, doc);
    }
    add("math.pi", Constant, None, None, "The number pi.");
    add("math.e", Constant, None, None, "The number e.");
    add("math.tau", Constant, None, None, "Two pi: a full turn, in radians.");
    add("math.inf", Constant, None, None, "Positive infinity, larger than any number.");
    add("math.nan", Constant, None, None, "Not a number.");

    add("random", Module, None, None, "Random numbers from a seedable generator. import random.");
    for (name, sig, doc) in [
        ("random", "random()", "A float from 0 up to but not including 1."),
        ("randint", "randint(a, b)", "A whole number from a to b, both included."),
        ("randrange", "randrange(start, stop, step=1)", "A whole number from range(start, stop, step)."),
        ("choice", "choice(values)", "One item, picked at random."),
        ("choices", "choices(values, k=1)", "k items picked at random, with repeats."),
        ("shuffle", "shuffle(items)", "Shuffles a list in place."),
        ("sample", "sample(values, k)", "k different items picked at random."),
        ("uniform", "uniform(a, b)", "A float between a and b."),
        ("seed", "seed(value=None)", "Seeds the generator, so the same seed gives the same numbers."),
    ] {
        add(leak(format!("random.{name}")), Function, Some(leak(sig.to_string())), None, doc);
    }
    // With the Python standard library (API 5), random is CPython's: the same
    // numbers for the same seed, and the rest of its functions.
    for (name, sig, doc) in [
        ("getrandbits", "getrandbits(k)", "An int of k random bits."),
        ("randbytes", "randbytes(n)", "n random bytes."),
        ("getstate", "getstate()", "The generator's state, to give back to setstate()."),
        ("setstate", "setstate(state)", "Puts back a state getstate() gave."),
        ("triangular", "triangular(low=0.0, high=1.0, mode=None)", "A float from a triangular distribution."),
        ("gauss", "gauss(mu=0.0, sigma=1.0)", "A float from a normal distribution."),
        ("normalvariate", "normalvariate(mu=0.0, sigma=1.0)", "A float from a normal distribution."),
        ("lognormvariate", "lognormvariate(mu, sigma)", "A float from a log-normal distribution."),
        ("expovariate", "expovariate(lambd=1.0)", "A float from an exponential distribution."),
        ("vonmisesvariate", "vonmisesvariate(mu, kappa)", "An angle from a von Mises distribution."),
        ("gammavariate", "gammavariate(alpha, beta)", "A float from a gamma distribution."),
        ("betavariate", "betavariate(alpha, beta)", "A float from a beta distribution, between 0 and 1."),
        ("paretovariate", "paretovariate(alpha)", "A float from a Pareto distribution."),
        ("weibullvariate", "weibullvariate(alpha, beta)", "A float from a Weibull distribution."),
        ("binomialvariate", "binomialvariate(n=1, p=0.5)", "How many of n trials succeed, each with chance p."),
    ] {
        add(leak(format!("random.{name}")), Function, Some(leak(sig.to_string())), None, doc);
    }
    add("random.Random", Type, Some("Random(seed=None)"), None, "A generator of its own, with every function of the module as a method.");
    add("random.SystemRandom", Type, Some("SystemRandom()"), None, "A generator drawing on the system's randomness; it cannot be seeded.");

    add("time", Module, None, None, "The clock. import time.");
    add("time.time", Function, Some("time()"), None, "Seconds since the epoch, now, as a float.");
    add("time.monotonic", Function, Some("monotonic()"), None, "Seconds from a clock that only moves forward, for measuring how long something takes.");
    add("time.parts", Function, Some("parts(seconds=None)"), None, "A dict of year, month, day, hour, minute, second, weekday (Monday is 0) and yearday for seconds, or for now, in the phone's time zone.");
    add("time.format", Function, Some("format(pattern, seconds=None)"), None, "seconds, or now, as text in a Unicode date pattern such as \"yyyy-MM-dd HH:mm\" or \"EEE d MMM\", with English names.");
    add("time.sleep", Function, Some("sleep(seconds)"), None, "sleep(0) returns. Anything longer raises RuntimeError: the keyboard has to keep answering keys, so a plugin waits with plugin.after(seconds, fn) instead.");
    for (name, sig, doc) in [
        ("time_ns", "time_ns()", "time() in whole nanoseconds, an int."),
        ("monotonic_ns", "monotonic_ns()", "monotonic() in whole nanoseconds, an int."),
        ("perf_counter", "perf_counter()", "The same clock as monotonic(), for timing code."),
        ("perf_counter_ns", "perf_counter_ns()", "perf_counter() in whole nanoseconds."),
        ("process_time", "process_time()", "The same clock as monotonic(): the plugin has no clock of its own."),
        ("process_time_ns", "process_time_ns()", "process_time() in whole nanoseconds."),
        ("thread_time", "thread_time()", "The same clock as monotonic()."),
        ("thread_time_ns", "thread_time_ns()", "thread_time() in whole nanoseconds."),
        ("struct_time", "struct_time(values)", "A date and time as nine numbers (year, month, day, hour, minute, second, weekday, yearday, dst) that unpack and index like a tuple, with names: t.tm_year, t.tm_mon."),
        ("gmtime", "gmtime(seconds=None)", "seconds, or now, as a struct_time in UTC."),
        ("localtime", "localtime(seconds=None)", "seconds, or now, as a struct_time in the phone's time zone."),
        ("mktime", "mktime(t)", "The seconds since the epoch of a struct_time or 9-tuple in the phone's time zone, a float."),
        ("strftime", "strftime(format, t=None)", "A struct_time, or now, as text in a % format: strftime(\"%Y-%m-%d %H:%M\")."),
        ("strptime", "strptime(text, format=\"%a %b %d %H:%M:%S %Y\")", "Text read with a % format, as a struct_time. Raises ValueError when it does not fit."),
        ("asctime", "asctime(t=None)", "A struct_time, or now, as text such as \"Tue Nov 14 22:13:20 2023\"."),
        ("ctime", "ctime(seconds=None)", "asctime(localtime(seconds))."),
    ] {
        add(leak(format!("time.{name}")), Function, Some(leak(sig.to_string())), None, doc);
    }
    add("time.timezone", Constant, None, None, "Seconds west of UTC of the phone's time zone: -3600 for UTC+1.");
    add("time.altzone", Constant, None, None, "The same as timezone: summer time is not told apart.");
    add("time.daylight", Constant, None, None, "0: summer time is not told apart.");
    add("time.tzname", Constant, None, None, "The time zone's name twice, as a tuple, such as (\"+06\", \"+06\").");

    add("json", Module, None, None, "JSON text to and from Python values. import json.");
    add("json.dumps", Function, Some("dumps(value, *, skipkeys=False, ensure_ascii=False, check_circular=True, allow_nan=True, cls=None, indent=None, separators=None, default=None, sort_keys=False)"), None, "value written as JSON text. Dicts keep their order unless sort_keys. Characters past ASCII are written as they are; ensure_ascii=True escapes them. separators=(\",\", \":\") writes it compactly. default(o) turns a value JSON has no form for into one it has; cls is a JSONEncoder subclass to write with.");
    add("json.loads", Function, Some("loads(text, *, cls=None, object_hook=None, parse_float=None, parse_int=None, parse_constant=None, object_pairs_hook=None)"), None, "JSON text (str or bytes) read as Python values. object_hook(d) replaces each object read, object_pairs_hook(pairs) gets its (key, value) pairs instead, parse_float(text) reads each number with a point (decimal.Decimal keeps it exact). Raises JSONDecodeError on bad JSON.");
    add("json.JSONEncoder", Type, Some("JSONEncoder(*, skipkeys=False, ensure_ascii=False, check_circular=True, allow_nan=True, sort_keys=False, indent=None, separators=None, default=None)"), None, "What dumps writes with. Subclass it and override default(self, o) to write values JSON has no form for, then pass cls= to dumps.");
    add("json.JSONDecoder", Type, Some("JSONDecoder(*, object_hook=None, parse_float=None, parse_int=None, parse_constant=None, strict=True, object_pairs_hook=None)"), None, "What loads reads with. decode(text) reads all of it; raw_decode(text, idx=0) reads one value and says where it ended.");
    add("json.JSONDecodeError", Type, Some("JSONDecodeError(msg, doc, pos)"), None, "The ValueError bad JSON raises: msg, and where it is, pos (a character), lineno and colno.");
    add("json.dump", Function, Some("dump(value, fp, **options)"), None, "dumps(value, **options) written to fp, a file-like object with write(), such as io.StringIO.");
    add("json.load", Function, Some("load(fp, **options)"), None, "loads(fp.read()): JSON read from a file-like object."); 

    add("re", Module, None, None, "Regular expressions, on a budgeted matcher. import re.");
    for (name, sig, doc) in [
        ("search", "search(pattern, text, flags=0)", "The first match of pattern anywhere in text, or None."),
        ("match", "match(pattern, text, flags=0)", "A match of pattern at the start of text, or None."),
        ("fullmatch", "fullmatch(pattern, text, flags=0)", "A match of pattern covering all of text, or None."),
        ("findall", "findall(pattern, text, flags=0)", "Every match: the whole match with no groups, the group with one, tuples with several."),
        ("finditer", "finditer(pattern, text, flags=0)", "A list of every match object."),
        ("sub", "sub(pattern, replacement, text, count=0, flags=0)", "text with matches replaced. replacement is text with \\1 or \\g<name>, or a function of the match."),
        ("subn", "subn(pattern, replacement, text, count=0, flags=0)", "Like sub, and how many were replaced, as a tuple."),
        ("split", "split(pattern, text, maxsplit=0, flags=0)", "text split at each match."),
        ("escape", "escape(text)", "text with every special character escaped."),
        ("compile", "compile(pattern, flags=0)", "A Pattern to use again: p = re.compile(r\"\\d+\"), then p.findall(text)."),
    ] {
        add(leak(format!("re.{name}")), Function, Some(leak(sig.to_string())), None, doc);
    }
    add("Pattern", Type, None, None, "What re.compile returns. Its methods are re's, without the pattern argument.");
    add("re.Pattern", Type, None, None, "The type of what re.compile returns, for isinstance() and annotations.");
    add("re.Match", Type, None, None, "The type of what re.search, re.match and re.fullmatch return, for isinstance() and annotations.");
    add("re.error", Type, None, None, "What a pattern that does not compile raises. Here it is ValueError.");
    add("re.Scanner", Type, Some("Scanner(lexicon, flags=0)"), None, "A lexer: lexicon is (pattern, action) pairs; scan(text) gives (results, rest), each action called with (scanner, token)."); 
    for (name, sig, doc) in [
        ("search", "search(text, pos=0, endpos=None)", "The first match anywhere in text, or None."),
        ("match", "match(text, pos=0, endpos=None)", "A match at the start of text, or None."),
        ("fullmatch", "fullmatch(text, pos=0, endpos=None)", "A match covering all of text, or None."),
        ("findall", "findall(text, pos=0, endpos=None)", "Every match: the whole match with no groups, the group with one, tuples with several."),
        ("finditer", "finditer(text, pos=0, endpos=None)", "A list of every match object."),
        ("sub", "sub(replacement, text, count=0)", "text with matches replaced."),
        ("subn", "subn(replacement, text, count=0)", "Like sub, and how many were replaced, as a tuple."),
        ("split", "split(text, maxsplit=0)", "text split at each match."),
    ] {
        add(leak(format!("Pattern.{name}")), Method, Some(leak(sig.to_string())), None, doc);
    }
    add("Pattern.pattern", Constant, None, None, "The pattern text.");
    add("Pattern.flags", Constant, None, None, "The flags, as a number.");
    add("Pattern.groups", Constant, None, None, "How many capturing groups the pattern has.");
    add("Pattern.groupindex", Constant, None, None, "The named groups, as a dict of name to number.");
    add("re.I", Constant, None, None, "Flag: ignore case.");
    add("re.IGNORECASE", Constant, None, None, "Flag: ignore case.");
    add("re.M", Constant, None, None, "Flag: ^ and $ match at each line.");
    add("re.MULTILINE", Constant, None, None, "Flag: ^ and $ match at each line.");
    add("re.S", Constant, None, None, "Flag: . matches a line break too.");
    add("re.DOTALL", Constant, None, None, "Flag: . matches a line break too.");
    add("re.X", Constant, None, None, "Flag: whitespace and # comments in the pattern are ignored.");
    add("re.VERBOSE", Constant, None, None, "Flag: whitespace and # comments in the pattern are ignored.");
    add("re.A", Constant, None, None, "Flag: \\d, \\w and \\s match ASCII characters only.");
    add("re.ASCII", Constant, None, None, "Flag: \\d, \\w and \\s match ASCII characters only.");
    add("re.U", Constant, None, None, "Flag: Unicode matching, which is already the default.");
    add("re.UNICODE", Constant, None, None, "Flag: Unicode matching, which is already the default.");
    add("re.NOFLAG", Constant, None, None, "No flags: 0.");

    add("sys", Module, None, None, "About the interpreter. import sys.");
    add("sys.version", Constant, None, None, "The interpreter's version line.");
    for (name, doc) in [
        ("version_info", "The Python version this interpreter follows, (3, 13, 0, \"final\", 0), with names: sys.version_info.major. Compare it with a tuple: sys.version_info >= (3, 10)."),
        ("hexversion", "version_info as one number."),
        ("maxsize", "The largest int: 2 ** 63 - 1."),
        ("maxunicode", "The largest code point: 0x10FFFF."),
        ("byteorder", "\"little\"."),
        ("platform", "\"android\"."),
        ("executable", "An empty string: there is no interpreter program."),
        ("argv", "An empty list: a plugin has no command line."),
        ("path", "The places imports look, as a list."),
        ("modules", "The modules imported so far, as a dict of name to module."),
        ("stdout", "Standard output: write() goes to the plugin log, as print() does. Assign another object with a write method to catch what print() writes."),
        ("stderr", "Standard error, the same log as stdout."),
        ("stdin", "Standard input, which is always empty."),
        ("meta_path", "The finders import asks, in order, for a module nothing else has: objects with find_spec(name, path, target)."),
        ("path_hooks", "An empty list: imports do not read folders."),
        ("path_importer_cache", "An empty dict."),
        ("prefix", "An empty string: there is no installation on disk."),
        ("base_prefix", "An empty string."),
        ("exec_prefix", "An empty string."),
        ("base_exec_prefix", "An empty string."),
        ("flags", "The command-line flags CPython would have: none set, readable by name (sys.flags.optimize)."),
        ("implementation", "The implementation, as CPython names it: sys.implementation.name is \"cpython\"."),
        ("float_info", "The float type's limits: sys.float_info.max, .epsilon and the rest."),
        ("int_info", "How ints are stored, as CPython reports it."),
        ("hash_info", "How hash() works, as CPython reports it."),
        ("warnoptions", "An empty list: there are no -W options."),
        ("stdlib_module_names", "CPython 3.13's standard library, as a set of top-level names. Plugins do not have all of it."),
        ("builtin_module_names", "The modules written in the interpreter itself, as a tuple."),
    ] {
        add(leak(format!("sys.{name}")), Constant, None, None, doc);
    }
    for (name, sig, doc) in [
        ("getrecursionlimit", "getrecursionlimit()", "How deep calls may nest: 1,000 unless setrecursionlimit changed it."),
        ("setrecursionlimit", "setrecursionlimit(limit)", "How deep calls may nest, up to 100,000. The phone's stack can still stop deep calls sooner, with RecursionError."),
        ("exit", "exit(status=None)", "Raises SystemExit, which ends the plugin's run unless something catches it."),
        ("intern", "intern(text)", "text itself."),
        ("getdefaultencoding", "getdefaultencoding()", "\"utf-8\"."),
        ("getfilesystemencoding", "getfilesystemencoding()", "\"utf-8\"."),
        ("getfilesystemencodeerrors", "getfilesystemencodeerrors()", "\"surrogateescape\", as CPython answers on Android."),
        ("exception", "exception()", "The exception being handled, or None outside an except."),
        ("excepthook", "excepthook(type, value, traceback)", "Writes an exception to the plugin log. Nothing calls one put in its place: the keyboard reports what the plugin does not catch."),
        ("exc_info", "exc_info()", "The exception being handled, as (type, value, None), or (None, None, None) outside an except."),
        ("getsizeof", "getsizeof(value)", "About how many bytes value takes, as 64-bit CPython counts them."),
    ] {
        add(leak(format!("sys.{name}")), Function, Some(leak(sig.to_string())), None, doc);
    }

    // ---- methods ----------------------------------------------------------
    add("Match", Type, None, None, "What re.search, re.match and re.fullmatch return when they match.");
    for (name, sig, doc) in [
        ("group", "group(*groups)", "The whole match, or the text of a group by number or name."),
        ("groups", "groups(default=None)", "Every group's text, as a tuple."),
        ("groupdict", "groupdict()", "The named groups' text, as a dict."),
        ("start", "start(group=0)", "Where the match, or a group, starts."),
        ("end", "end(group=0)", "Where the match, or a group, ends."),
        ("span", "span(group=0)", "(start, end) of the match or a group."),
    ] {
        add(leak(format!("Match.{name}")), Method, Some(leak(sig.to_string())), None, doc);
    }

    for (name, sig, doc) in [
        ("upper", "upper()", "The text in capital letters."),
        ("lower", "lower()", "The text in small letters."),
        ("casefold", "casefold()", "The text folded for comparing: small letters, accents dropped."),
        ("title", "title()", "Each word with a capital first letter."),
        ("capitalize", "capitalize()", "The first character capital, the rest small."),
        ("swapcase", "swapcase()", "Capitals small and small letters capital."),
        ("strip", "strip(chars=None)", "The text without leading and trailing whitespace, or chars."),
        ("lstrip", "lstrip(chars=None)", "The text without leading whitespace, or chars."),
        ("rstrip", "rstrip(chars=None)", "The text without trailing whitespace, or chars."),
        ("replace", "replace(old, new, count=-1)", "The text with old replaced by new, count times or everywhere."),
        ("split", "split(sep=None, maxsplit=-1)", "A list of the parts between sep; with no sep, the words."),
        ("rsplit", "rsplit(sep=None, maxsplit=-1)", "Like split, counting maxsplit from the end."),
        ("splitlines", "splitlines()", "A list of the lines."),
        ("join", "join(items)", "The strings of items joined with this text between them."),
        ("startswith", "startswith(prefix)", "Whether the text starts with prefix, or any of a tuple of them."),
        ("endswith", "endswith(suffix)", "Whether the text ends with suffix, or any of a tuple of them."),
        ("find", "find(sub, start=0, end=None)", "Where sub first is, or -1."),
        ("rfind", "rfind(sub, start=0, end=None)", "Where sub last is, or -1."),
        ("index", "index(sub, start=0, end=None)", "Where sub first is. Raises ValueError when it is not there."),
        ("rindex", "rindex(sub, start=0, end=None)", "Where sub last is. Raises ValueError when it is not there."),
        ("count", "count(sub)", "How many times sub is in the text."),
        ("partition", "partition(sep)", "(before, sep, after) at the first sep."),
        ("rpartition", "rpartition(sep)", "(before, sep, after) at the last sep."),
        ("zfill", "zfill(width)", "The text padded with zeros on the left to width."),
        ("ljust", "ljust(width, fill=\" \")", "The text padded on the right to width."),
        ("rjust", "rjust(width, fill=\" \")", "The text padded on the left to width."),
        ("center", "center(width, fill=\" \")", "The text padded on both sides to width."),
        ("isdigit", "isdigit()", "Whether every character is a digit."),
        ("isnumeric", "isnumeric()", "Whether every character is numeric."),
        ("isalpha", "isalpha()", "Whether every character is a letter."),
        ("isalnum", "isalnum()", "Whether every character is a letter or a digit."),
        ("isspace", "isspace()", "Whether every character is whitespace."),
        ("isupper", "isupper()", "Whether the letters are all capitals."),
        ("islower", "islower()", "Whether the letters are all small."),
        ("istitle", "istitle()", "Whether each word starts with a capital."),
        ("removeprefix", "removeprefix(prefix)", "The text without prefix at its start."),
        ("removesuffix", "removesuffix(suffix)", "The text without suffix at its end."),
        ("format", "format(*args, **named)", "The text with {} fields filled, as an f-string would."),
        ("format_map", "format_map(mapping)", "Like format, with the named fields from a dict."),
        ("encode", "encode(encoding=\"utf-8\")", "The UTF-8 bytes of the text."),
        ("translate", "translate(table)", "The text with each character the table maps replaced, or dropped where it maps to None. str.maketrans builds the table."),
        ("maketrans", "maketrans(x, y=None, drop=None)", "str.maketrans(\"ab\", \"xy\", \"z\"): a table for translate, from two strings of equal length (and characters to drop), or from a dict."),
        ("expandtabs", "expandtabs(tabsize=8)", "The text with each tab replaced by spaces up to the next tab stop."),
        ("isidentifier", "isidentifier()", "Whether the text could be a Python name."),
        ("isascii", "isascii()", "Whether every character is ASCII."),
        ("isdecimal", "isdecimal()", "Whether every character is a decimal digit, in any script."),
        ("isprintable", "isprintable()", "Whether no character is a control or other invisible character."),
    ] {
        add(leak(format!("str.{name}")), Method, Some(leak(sig.to_string())), None, doc);
    }
    for (name, sig, doc) in [
        ("append", "append(item)", "Adds item at the end."),
        ("extend", "extend(items)", "Adds every item of items at the end."),
        ("pop", "pop(index=-1)", "Removes and returns the item at index, the last one by default."),
        ("insert", "insert(index, item)", "Puts item before index."),
        ("remove", "remove(item)", "Removes the first item equal to item. Raises ValueError when there is none."),
        ("index", "index(item, start=0)", "Where the first item equal to item is. Raises ValueError when there is none."),
        ("count", "count(item)", "How many items equal item."),
        ("sort", "sort(key=None, reverse=False)", "Sorts the list in place."),
        ("reverse", "reverse()", "Reverses the list in place."),
        ("clear", "clear()", "Removes every item."),
        ("copy", "copy()", "A new list with the same items."),
    ] {
        add(leak(format!("list.{name}")), Method, Some(leak(sig.to_string())), None, doc);
    }
    for (name, sig, doc) in [
        ("keys", "keys()", "A list of the keys, in the order they were added."),
        ("values", "values()", "A list of the values."),
        ("items", "items()", "A list of (key, value) pairs: for key, value in d.items()."),
        ("get", "get(key, default=None)", "The value under key, or default when there is none."),
        ("pop", "pop(key, default)", "Removes key and returns its value, or default. Raises KeyError when there is neither."),
        ("popitem", "popitem()", "Removes and returns the last (key, value) pair."),
        ("setdefault", "setdefault(key, default=None)", "The value under key, first setting it to default when there is none."),
        ("update", "update(other, **values)", "Copies every key and value of other in, then the key=value arguments."),
        ("fromkeys", "fromkeys(keys, value=None)", "dict.fromkeys(keys, 0): a new dict with each key set to value."),
        ("clear", "clear()", "Removes every key."),
        ("copy", "copy()", "A new dict with the same keys and values."),
    ] {
        add(leak(format!("dict.{name}")), Method, Some(leak(sig.to_string())), None, doc);
    }
    for (name, sig, doc) in [
        ("hex", "hex()", "The bytes as hexadecimal text."),
        ("decode", "decode(encoding=\"utf-8\")", "The bytes read as UTF-8 text."),
        ("fromhex", "fromhex(text)", "bytes.fromhex(\"cafe\"): bytes read from hexadecimal text."),
    ] {
        add(leak(format!("bytes.{name}")), Method, Some(leak(sig.to_string())), None, doc);
    }
    for (name, sig, doc) in [
        ("add", "add(item)", "Adds item."),
        ("discard", "discard(item)", "Removes item if it is there."),
        ("remove", "remove(item)", "Removes item. Raises KeyError when it is not there."),
        ("pop", "pop()", "Removes and returns some item."),
        ("clear", "clear()", "Removes every item."),
        ("copy", "copy()", "A new set with the same items."),
        ("update", "update(other)", "Adds every item of other."),
        ("union", "union(other)", "A new set of the items in either."),
        ("intersection", "intersection(other)", "A new set of the items in both."),
        ("difference", "difference(other)", "A new set of the items not in other."),
        ("symmetric_difference", "symmetric_difference(other)", "A new set of the items in exactly one of them."),
        ("issubset", "issubset(other)", "Whether every item is in other."),
        ("issuperset", "issuperset(other)", "Whether every item of other is in this set."),
        ("isdisjoint", "isdisjoint(other)", "Whether no item is in both."),
    ] {
        add(leak(format!("set.{name}")), Method, Some(leak(sig.to_string())), None, doc);
    }
    for (name, sig, doc) in [
        ("count", "count(item)", "How many items equal item."),
        ("index", "index(item)", "Where the first item equal to item is. Raises ValueError when there is none."),
    ] {
        add(leak(format!("tuple.{name}")), Method, Some(leak(sig.to_string())), None, doc);
    }

    entries.extend(crate::package::entries(&leak));
    // requests, httpx and urllib.request, which the host gives plugins beside the package.
    entries.extend(crate::package::library_entries(&leak));

    let mut by_path = HashMap::new();
    let mut by_parent: HashMap<&'static str, Vec<usize>> = HashMap::new();
    for (i, e) in entries.iter().enumerate() {
        by_path.insert(e.path, i);
        by_parent.entry(e.parent()).or_default().push(i);
    }
    Model { entries, by_path, by_parent, ui: ui_shapes() }
}

/// Paths built in a loop live as long as the model, which is the whole process.
fn leak(s: String) -> &'static str {
    Box::leak(s.into_boxed_str())
}

/// The entry for a method name on a value of [type_name], or the first value
/// type that has a method of that name when the type is not known.
pub fn method(type_name: Option<&str>, name: &str) -> Option<&'static ApiEntry> {
    let m = model();
    if let Some(t) = type_name {
        return m.find(&format!("{t}.{name}"));
    }
    VALUE_TYPES.iter().find_map(|t| m.find(&format!("{t}.{name}")))
}
