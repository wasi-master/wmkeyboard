//! Code that never runs in the keyboard, found before the checks so they
//! leave it alone, and how each module of a package gets loaded.
//!
//! Dead code: branches on the Python version or the platform that come out
//! the other way here (`if PY2:`, `if sys.platform == "win32":`,
//! `if sys.version_info >= (3, 14):`), and the `except ImportError:` fallback
//! of an import that works. A test may go through a name the module sets
//! (`PY2 = sys.version_info[0] == 2`) or imports from another module of the
//! package (`from ._compat import WIN`), or call a small helper of the
//! package's that looks for another package (`if _can_import("lxml"):`).
//!
//! Load modes: a module that only dead code imports never loads. One imported
//! only under `try: ... except ImportError:` can fail to import and nothing
//! notices. One imported only inside functions, or that nothing imports and
//! is private, a test or a command line, loads only when that code runs: what
//! fails in it fails that feature, not the package.

use std::cmp::Ordering;
use std::collections::{HashMap, HashSet};
use std::sync::OnceLock;

use wm_python_tooling::ast::{Expr, ExprKind, Handler, Params, Stmt, StmtKind};
use wm_python_tooling::text::Span;

use crate::probe::Probe;
use crate::program::{resolve, Guard, ImportKind, ModFile, Program};

/// What the keyboard answers for the values branch tests read, asked of the
/// interpreter once.
#[derive(Clone, Debug)]
pub(crate) struct Host {
    pub version: Option<(i64, i64, i64)>,
    pub platform: Option<String>,
    pub os_name: Option<String>,
    /// `module.name` for the members packages test with `hasattr`, and whether each is there.
    pub members: HashMap<String, bool>,
    /// `platform.python_implementation()` and `platform.system()`.
    pub implementation: Option<String>,
    pub system: Option<String>,
}

/// What packages ask `hasattr` about to tell one Python from another.
const ASKED: &[(&str, &[&str])] = &[
    (
        "sys",
        &[
            "pypy_version_info", "getwindowsversion", "_getframe", "getrefcount", "implementation", "set_int_max_str_digits",
            "get_int_max_str_digits", "_is_gil_enabled", "getsizeof", "setrecursionlimit", "getrecursionlimit", "exception",
            "monitoring", "settrace", "gettrace", "setprofile", "is_finalizing", "orig_argv", "stdlib_module_names",
            "builtin_module_names", "flags", "float_info", "int_info", "hash_info", "abiflags", "frozen", "ps1", "base_prefix",
            "real_prefix", "gettotalrefcount", "audit", "addaudithook", "unraisablehook", "_current_frames", "activate_stack_trampoline",
        ],
    ),
    ("os", &["fork", "register_at_fork", "add_dll_directory", "getuid", "geteuid", "sched_getaffinity", "process_cpu_count", "cpu_count", "fspath", "PathLike", "getpid", "symlink", "O_BINARY"]),
    ("builtins", &["ExceptionGroup", "BaseExceptionGroup", "aiter", "anext", "breakpoint", "EncodingWarning"]),
    // Windows' socket errors, and system calls only some systems have.
    ("errno", &["WSAECONNRESET", "WSAECONNABORTED", "WSAETIMEDOUT", "WSAEWOULDBLOCK", "WSAEINPROGRESS", "WSAEINTR", "WSAEINVAL", "WSAENOTSOCK", "WSAEADDRINUSE", "ENOTSUP", "ESHUTDOWN", "ECONNABORTED", "EPROTOTYPE"]),
    ("socket", &["AF_UNIX", "AF_INET6", "SO_REUSEPORT", "SO_EXCLUSIVEADDRUSE", "TCP_KEEPIDLE", "TCP_KEEPALIVE", "TCP_KEEPINTVL", "TCP_KEEPCNT", "MSG_NOSIGNAL", "IPPROTO_IPV6", "IPV6_V6ONLY", "SIO_KEEPALIVE_VALS", "ioctl", "socketpair", "fromfd", "sethostname", "if_nameindex", "AF_PACKET", "AF_BLUETOOTH", "SOCK_NONBLOCK", "SOCK_CLOEXEC"]),
    ("signal", &["SIGPIPE", "SIGALRM", "SIGCHLD", "SIGHUP", "SIGBREAK", "SIGKILL", "SIGQUIT", "SIGUSR1", "SIGUSR2", "SIGWINCH", "CTRL_C_EVENT", "CTRL_BREAK_EVENT", "setitimer", "pthread_sigmask", "siginterrupt", "set_wakeup_fd", "alarm", "pause"]),
    ("select", &["poll", "epoll", "kqueue", "devpoll", "PIPE_BUF"]),
    ("time", &["tzset", "clock_gettime", "clock_gettime_ns", "monotonic_ns", "perf_counter_ns", "thread_time"]),
    ("asyncio", &["timeout", "TaskGroup", "Runner", "to_thread", "eager_task_factory", "QueueShutDown"]),
    ("typing", &["Self", "TypeAlias", "ParamSpec", "TypeVarTuple", "Unpack", "override", "TypeIs", "ReadOnly", "NoDefault", "get_overloads", "dataclass_transform", "reveal_type", "LiteralString", "Never", "assert_never", "Required", "NotRequired", "Annotated", "TypeGuard"]),
];

thread_local! {
    /// For `hasattr` on a module of the standard library the table above does not list.
    static ASK: std::cell::RefCell<Option<Probe>> = const { std::cell::RefCell::new(None) };
}

/// Whether the standard library's [module] has [name], asked of the
/// interpreter; None when [module] is not one of its modules.
fn stdlib_has(module: &str, name: &str) -> Option<bool> {
    let top = module.split('.').next().unwrap_or(module);
    if top == "wm" || crate::analyse::library_root(top) || wm_python::host::v5::library_modules().any(|m| m == module) {
        return None;
    }
    ASK.with(|cell| {
        let mut slot = cell.borrow_mut();
        let probe = slot.get_or_insert_with(Probe::new);
        probe.module_exists(module).then(|| probe.member_exists(module, name))
    })
}

impl Host {
    /// The answers for this build, worked out once per process.
    pub fn get() -> &'static Host {
        static HOST: OnceLock<Host> = OnceLock::new();
        HOST.get_or_init(|| Host::of(&mut Probe::new()))
    }

    fn of(probe: &mut Probe) -> Host {
        let version = version_of(probe);
        let mut test = |src: String| probe.source_runs(&src);
        let platforms = ["android", "linux", "darwin", "win32", "cygwin", "emscripten", "wasi", "ios", "freebsd"];
        let platform = platforms
            .iter()
            .find(|p| test(format!("import sys\nif sys.platform != '{p}':\n    raise ValueError('p')\n")))
            .map(|p| p.to_string());
        let os_name = ["posix", "nt", "java"]
            .iter()
            .find(|n| test(format!("import os\nif os.name != '{n}':\n    raise ValueError('n')\n")))
            .map(|n| n.to_string());
        let implementation = ["CPython", "PyPy", "IronPython", "Jython", "GraalVM"]
            .iter()
            .find(|n| test(format!("import platform\nif platform.python_implementation() != '{n}':\n    raise ValueError('n')\n")))
            .map(|n| n.to_string());
        let system = ["Android", "Linux", "Darwin", "Windows", "Java", "iOS", "Emscripten", "FreeBSD"]
            .iter()
            .find(|n| test(format!("import platform\nif platform.system() != '{n}':\n    raise ValueError('n')\n")))
            .map(|n| n.to_string());
        let mut members = HashMap::new();
        for (module, names) in ASKED {
            for name in *names {
                members.insert(format!("{module}.{name}"), probe.member_exists(module, name));
            }
        }
        Host { version, platform, os_name, members, implementation, system }
    }

    fn value(&self, qualified: &str) -> Option<Val> {
        let (major, minor, micro) = self.version.unwrap_or((-1, -1, -1));
        let known = self.version.is_some();
        Some(match qualified {
            "sys.version_info" if known => {
                Val::Tuple(vec![Val::Int(major), Val::Int(minor), Val::Int(micro), Val::Str("final".into()), Val::Int(0)])
            }
            "sys.version_info.major" if known => Val::Int(major),
            "sys.version_info.minor" if known => Val::Int(minor),
            "sys.version_info.micro" if known => Val::Int(micro),
            "sys.hexversion" if known => Val::Int((major << 24) | (minor << 16) | (micro << 8) | 0xF0),
            "sys.version_info.releaselevel" if known => Val::Str("final".into()),
            "sys.platform" => Val::Str(self.platform.clone()?),
            "os.name" => Val::Str(self.os_name.clone()?),
            // A plugin's environment is empty: as an empty container, `"X" in os.environ` is false.
            "os.environ" => Val::Tuple(Vec::new()),
            "typing.TYPE_CHECKING" | "typing_extensions.TYPE_CHECKING" => Val::Bool(false),
            _ => return None,
        })
    }
}

/// `sys.version_info[:3]` as the interpreter answers it: only `sys` is imported.
fn version_of(probe: &mut Probe) -> Option<(i64, i64, i64)> {
    let mut test = |src: String| probe.source_runs(&src);
    let minor = (0..=40).find(|m| test(format!("import sys\nif sys.version_info[:2] != (3, {m}):\n    raise ValueError('v')\n")))?;
    (0..=40)
        .find(|u| test(format!("import sys\nif sys.version_info[:3] != (3, {minor}, {u}):\n    raise ValueError('v')\n")))
        .map(|u| (3, minor, u))
}

/// The keyboard's Python version, asked once per process; 3.12.0 if the
/// interpreter's answer cannot be read.
pub(crate) fn python_version() -> (u32, u32, u32) {
    static V: OnceLock<(u32, u32, u32)> = OnceLock::new();
    *V.get_or_init(|| match version_of(&mut Probe::new()) {
        Some((a, b, c)) => (a as u32, b as u32, c as u32),
        None => (3, 12, 0),
    })
}

/// A value a branch test can be worked out to.
#[derive(Clone, Debug, PartialEq)]
pub(crate) enum Val {
    None,
    Bool(bool),
    Int(i64),
    Str(String),
    Tuple(Vec<Val>),
}

impl Val {
    fn truthy(&self) -> bool {
        match self {
            Val::None => false,
            Val::Bool(b) => *b,
            Val::Int(i) => *i != 0,
            Val::Str(s) => !s.is_empty(),
            Val::Tuple(t) => !t.is_empty(),
        }
    }

    fn number(&self) -> Option<i64> {
        match self {
            Val::Bool(b) => Some(*b as i64),
            Val::Int(i) => Some(*i),
            _ => None,
        }
    }

    fn compare(&self, other: &Val) -> Option<Ordering> {
        if let (Some(a), Some(b)) = (self.number(), other.number()) {
            return Some(a.cmp(&b));
        }
        match (self, other) {
            (Val::Str(a), Val::Str(b)) => Some(a.cmp(b)),
            (Val::Tuple(a), Val::Tuple(b)) => {
                for (x, y) in a.iter().zip(b) {
                    match x.compare(y)? {
                        Ordering::Equal => continue,
                        o => return Some(o),
                    }
                }
                Some(a.len().cmp(&b.len()))
            }
            (Val::None, Val::None) => Some(Ordering::Equal),
            _ => None,
        }
    }

    fn equals(&self, other: &Val) -> Option<bool> {
        match self.compare(other) {
            Some(o) => Some(o == Ordering::Equal),
            // Unlike kinds (a string and a number) are never equal.
            None => matches!((self, other), (Val::Str(_), Val::Int(_) | Val::Bool(_) | Val::Tuple(_) | Val::None) | (Val::Int(_) | Val::Bool(_) | Val::Tuple(_) | Val::None, Val::Str(_))).then_some(false),
        }
    }

    fn contains(&self, item: &Val) -> Option<bool> {
        match (self, item) {
            (Val::Str(s), Val::Str(i)) => Some(s.contains(i.as_str())),
            (Val::Tuple(t), _) => {
                let mut unknown = false;
                for x in t {
                    match x.equals(item) {
                        Some(true) => return Some(true),
                        Some(false) => {}
                        None => unknown = true,
                    }
                }
                (!unknown).then_some(false)
            }
            _ => None,
        }
    }
}

/// The names each module sets to a value a test can use, by module name.
pub(crate) type Consts = HashMap<String, HashMap<String, Val>>;

/// What every module of the package is worked out against.
#[derive(Clone, Copy)]
pub(crate) struct World<'a> {
    pub program: &'a Program,
    pub host: &'a Host,
    /// Whether importing this module is sure to fail in the keyboard.
    pub missing: &'a dyn Fn(&str) -> bool,
}

/// Works out what [file]'s expressions say in the keyboard.
#[derive(Clone, Copy)]
pub(crate) struct Eval<'a> {
    pub file: &'a ModFile,
    pub world: World<'a>,
    pub consts: &'a Consts,
    /// While the module's own constants are being worked out: what its names
    /// hold at this point. Afterwards, None, and [consts] has them.
    pub local: Option<&'a State>,
    /// Inside a helper being called: what its own names hold.
    pub frame: Option<&'a State>,
    /// How many helpers deep this is.
    pub depth: u8,
}

/// Helpers called by helpers are followed this far.
const MAX_DEPTH: u8 = 6;

/// How a helper's statements come out.
enum Flow {
    /// Past the last of them.
    On,
    Return(Val),
    /// An import in them fails.
    NoModule,
    /// It cannot be known.
    Unknown,
}

fn is_package(file: &ModFile) -> bool {
    file.path.ends_with("/__init__.py")
}

impl<'a> Eval<'a> {
    /// The dotted name [e] stands for when it reaches a module or a member of
    /// one: `sys.version_info`, `pkg._compat.WIN`.
    fn qualified(&self, e: &Expr) -> Option<String> {
        match &e.kind {
            ExprKind::Name(_) => {
                let symbol = self.file.source.doc.analysis.symbol_at(e.span.start)?;
                let (module, member) = symbol.import.as_ref()?;
                if !symbol.writes.is_empty() {
                    return None;
                }
                let module = resolve(module, &self.file.name, is_package(self.file))?;
                Some(match member {
                    Some(m) => format!("{module}.{m}"),
                    None => module,
                })
            }
            ExprKind::Attribute { value, attr, .. } => Some(format!("{}.{attr}", self.qualified(value)?)),
            _ => None,
        }
    }

    /// The value of a dotted name: the host's, or a constant of a package module.
    fn named(&self, qualified: &str) -> Option<Val> {
        if let Some(v) = self.world.host.value(qualified) {
            return Some(v);
        }
        let (module, name) = qualified.rsplit_once('.')?;
        self.consts.get(module)?.get(name).cloned()
    }

    pub fn eval(&self, e: &Expr) -> Option<Val> {
        match &e.kind {
            ExprKind::Const(c) => Some(match *c {
                "True" => Val::Bool(true),
                "False" => Val::Bool(false),
                _ => Val::None,
            }),
            ExprKind::Number => number(&self.file.source.text(e.span)),
            ExprKind::Str { value: Some(v), fstring: false, .. } => Some(Val::Str(v.clone())),
            ExprKind::Tuple(items) | ExprKind::List(items) => items.iter().map(|i| self.eval(i)).collect::<Option<Vec<_>>>().map(Val::Tuple),
            ExprKind::Name(n) => {
                if n == "TYPE_CHECKING" {
                    return Some(Val::Bool(false));
                }
                if let Some(v) = self.frame.and_then(|f| f.get(n)) {
                    return v.clone();
                }
                if let Some(q) = self.qualified(e) {
                    return self.named(&q);
                }
                // A name this module sets, read anywhere in it.
                let symbol = self.file.source.doc.analysis.symbol_at(e.span.start)?;
                // A helper may run after another function has changed a
                // name it declares `global`.
                if symbol.scope != 0 || (self.frame.is_some() && !symbol.mentions.is_empty()) {
                    return None;
                }
                match self.local {
                    Some(state) => state.get(n).cloned().flatten(),
                    None => self.consts.get(&self.file.name)?.get(n).cloned(),
                }
            }
            ExprKind::Attribute { .. } => self.named(&self.qualified(e)?),
            ExprKind::Subscript { value, index } => {
                let Val::Tuple(items) = self.eval(value)? else { return None };
                match &index.kind {
                    ExprKind::Slice { lower, upper, step: None } => {
                        let len = items.len() as i64;
                        let bound = |b: &Option<Box<Expr>>, default: i64| -> Option<i64> {
                            match b {
                                None => Some(default),
                                Some(x) => {
                                    let i = self.eval(x)?.number()?;
                                    Some(if i < 0 { (len + i).max(0) } else { i.min(len) })
                                }
                            }
                        };
                        let (lo, hi) = (bound(lower, 0)?, bound(upper, len)?);
                        Some(Val::Tuple(if lo < hi { items[lo as usize..hi as usize].to_vec() } else { Vec::new() }))
                    }
                    _ => {
                        let i = self.eval(index)?.number()?;
                        let i = if i < 0 { items.len() as i64 + i } else { i };
                        items.get(usize::try_from(i).ok()?).cloned()
                    }
                }
            }
            ExprKind::Unary { op, operand } => {
                let v = self.eval(operand)?;
                match *op {
                    "not" => Some(Val::Bool(!v.truthy())),
                    "-" => Some(Val::Int(-v.number()?)),
                    _ => None,
                }
            }
            ExprKind::BoolOp { op, left, right } => {
                let l = self.eval(left);
                match (*op, l) {
                    ("and", Some(l)) if !l.truthy() => Some(l),
                    ("or", Some(l)) if l.truthy() => Some(l),
                    (_, Some(_)) => self.eval(right),
                    // Unknown on the left: only the truth of the whole can be known.
                    ("and", None) => self.eval(right).filter(|r| !r.truthy()).map(|_| Val::Bool(false)),
                    ("or", None) => self.eval(right).filter(Val::truthy).map(|_| Val::Bool(true)),
                    _ => None,
                }
            }
            ExprKind::Compare { left, ops } => {
                let mut current = self.eval(left)?;
                for (op, right) in ops {
                    let r = self.eval(right)?;
                    let ok = match *op {
                        "==" => current.equals(&r)?,
                        "!=" => !current.equals(&r)?,
                        "<" => current.compare(&r)? == Ordering::Less,
                        "<=" => current.compare(&r)? != Ordering::Greater,
                        ">" => current.compare(&r)? == Ordering::Greater,
                        ">=" => current.compare(&r)? != Ordering::Less,
                        "in" => r.contains(&current)?,
                        "not in" => !r.contains(&current)?,
                        "is" if matches!(r, Val::None | Val::Bool(_)) => current == r,
                        "is not" if matches!(r, Val::None | Val::Bool(_)) => current != r,
                        _ => return None,
                    };
                    if !ok {
                        return Some(Val::Bool(false));
                    }
                    current = r;
                }
                Some(Val::Bool(true))
            }
            // os.environ.get("X"), platform.python_implementation(), bool(x)
            ExprKind::Call { func, args, keywords, .. } if keywords.is_empty() && self.known_callee(func).is_some() => {
                match (self.known_callee(func)?, args.len()) {
                    // Nothing is set in a plugin's environment: the default.
                    ("os.environ.get" | "os.getenv", 1) => Some(Val::None),
                    ("os.environ.get" | "os.getenv", 2) => self.eval(&args[1]),
                    ("platform.python_implementation", 0) => self.world.host.implementation.clone().map(Val::Str),
                    ("platform.system", 0) => self.world.host.system.clone().map(Val::Str),
                    // Not None: a spec is only ever tested for being there. A
                    // dotted name raises when the package above it is missing.
                    ("importlib.util.find_spec", 1) => match self.eval(&args[0])? {
                        Val::Str(m) if !m.contains('.') => Some(if (self.world.missing)(&m) { Val::None } else { Val::Bool(true) }),
                        _ => None,
                    },
                    ("bool", 1) => self.eval(&args[0]).map(|v| Val::Bool(v.truthy())),
                    _ => None,
                }
            }
            // hasattr(sys, "pypy_version_info")
            ExprKind::Call { func, args, keywords, .. } if keywords.is_empty() && args.len() == 2 && matches!(&func.kind, ExprKind::Name(n) if n == "hasattr") => {
                let module = self.qualified(&args[0])?;
                let ExprKind::Str { value: Some(name), fstring: false, .. } = &args[1].kind else { return None };
                match self.world.host.members.get(&format!("{module}.{name}")) {
                    Some(b) => Some(Val::Bool(*b)),
                    None => stdlib_has(&module, name).map(Val::Bool),
                }
            }
            // _has_tornado(), api_implementation.Type()
            ExprKind::Call { func, args, keywords, .. } if keywords.is_empty() && self.helper(func).is_some() => self.call(func, args),
            ExprKind::Call { func, args, keywords, .. } if keywords.is_empty() && args.len() == 1 => {
                let ExprKind::Attribute { value, attr, .. } = &func.kind else { return None };
                let Val::Str(s) = self.eval(value)? else { return None };
                let prefixes = match self.eval(&args[0])? {
                    Val::Str(p) => vec![p],
                    Val::Tuple(t) => t.into_iter().map(|v| if let Val::Str(p) = v { Some(p) } else { None }).collect::<Option<Vec<_>>>()?,
                    _ => return None,
                };
                match attr.as_str() {
                    "startswith" => Some(Val::Bool(prefixes.iter().any(|p| s.starts_with(p.as_str())))),
                    "endswith" => Some(Val::Bool(prefixes.iter().any(|p| s.ends_with(p.as_str())))),
                    _ => None,
                }
            }
            _ => None,
        }
    }

    /// The function [func] names when the keyboard's answer to calling it is
    /// known whatever the plugin: environment lookups, the platform's name,
    /// and the builtin `bool` (unless the module binds its own).
    fn known_callee(&self, func: &Expr) -> Option<&'static str> {
        if let ExprKind::Name(n) = &func.kind {
            let own = self.file.source.doc.analysis.symbol_at(func.span.start).is_some_and(|s| !s.writes.is_empty() || s.import.is_some());
            return (n == "bool" && !own).then_some("bool");
        }
        match self.qualified(func)?.as_str() {
            "os.environ.get" => Some("os.environ.get"),
            "os.getenv" => Some("os.getenv"),
            "platform.python_implementation" => Some("platform.python_implementation"),
            "platform.system" => Some("platform.system"),
            "importlib.util.find_spec" => Some("importlib.util.find_spec"),
            _ => None,
        }
    }

    /// The function of the package's own that [func] names: one `def` at the
    /// top of a module, with no decorator and nothing else bound to its name.
    fn helper(&self, func: &Expr) -> Option<(&'a ModFile, &'a Params, &'a [Stmt])> {
        let (file, name) = match &func.kind {
            ExprKind::Name(n) if self.qualified(func).is_none() => {
                let symbol = self.file.source.doc.analysis.symbol_at(func.span.start)?;
                if symbol.scope != 0 {
                    return None;
                }
                (self.file, n.clone())
            }
            ExprKind::Name(_) | ExprKind::Attribute { .. } => {
                let q = self.qualified(func)?;
                let (module, name) = q.rsplit_once('.')?;
                (self.world.program.get(module)?, name.to_string())
            }
            _ => return None,
        };
        let symbol = file.source.doc.analysis.scopes[0].names.get(&name).and_then(|id| file.source.doc.analysis.symbols.get(*id))?;
        if !symbol.writes.is_empty() || !symbol.mentions.is_empty() || symbol.import.is_some() {
            return None;
        }
        let body = file.source.body();
        let at = body.iter().position(|s| matches!(&s.kind, StmtKind::Def { name: n, .. } if *n == name))?;
        if at > 0 && matches!(&body[at - 1].kind, StmtKind::Unsupported { what: "decorators", .. }) {
            return None;
        }
        // Calling an `async def` or a generator runs none of it.
        let start = body[at].span.start;
        let is_async = start >= 6 && file.source.text(Span::new(start - 6, start)).trim_end() == "async";
        match &body[at].kind {
            StmtKind::Def { params, body, .. } if params.vararg.is_none() && params.kwarg.is_none() && !is_async && !yields(body) => Some((file, params, body)),
            _ => None,
        }
    }

    /// What calling the helper [func] with [args] gives back, when it only
    /// tests what can be worked out and looks for modules.
    fn call(&self, func: &Expr, args: &[Expr]) -> Option<Val> {
        let (file, params, body) = self.helper(func)?;
        if self.depth >= MAX_DEPTH || args.len() > params.params.len() {
            return None;
        }
        // A module's names as they stand now hold only for its own helpers.
        let local = if file.name == self.file.name { self.local } else { None };
        let callee = Eval { file, local, frame: None, depth: self.depth + 1, ..*self };
        let mut frame = State::new();
        for (i, p) in params.params.iter().enumerate() {
            let value = match (args.get(i), &p.default) {
                (Some(a), _) => self.eval(a),
                (None, Some(d)) => callee.eval(d),
                (None, None) => return None,
            };
            frame.insert(p.name.clone(), value);
        }
        match callee.run(body, &mut frame) {
            Flow::Return(v) => Some(v),
            Flow::On => Some(Val::None),
            Flow::NoModule | Flow::Unknown => None,
        }
    }

    /// The module `importlib.import_module("x")` or `__import__("x")` loads.
    fn imports_by_name(&self, e: &Expr) -> Option<String> {
        let ExprKind::Call { func, args, keywords, .. } = &e.kind else { return None };
        let loads = matches!(&func.kind, ExprKind::Name(n) if n == "__import__") || self.qualified(func).as_deref() == Some("importlib.import_module");
        if !loads || args.len() != 1 || !keywords.is_empty() {
            return None;
        }
        match self.eval(&args[0])? {
            Val::Str(m) if !m.is_empty() && !m.starts_with('.') => Some(m),
            _ => None,
        }
    }

    /// Runs a helper's statements, its names in [frame]. Anything that could
    /// raise what cannot be foreseen here ends it as unknown.
    fn run(&self, body: &[Stmt], frame: &mut State) -> Flow {
        for s in body {
            let here = Eval { frame: Some(&*frame), ..*self };
            let flow = match &s.kind {
                StmtKind::Pass | StmtKind::Global(_) => Flow::On,
                StmtKind::Expr(e) if matches!(e.kind, ExprKind::Str { .. }) => Flow::On,
                StmtKind::Expr(e) => match here.imports_by_name(e) {
                    Some(m) if (self.world.missing)(&m) => Flow::NoModule,
                    Some(_) => Flow::On,
                    None => Flow::Unknown,
                },
                StmtKind::Import(names) => {
                    if names.iter().any(|n| (self.world.missing)(&n.name)) {
                        Flow::NoModule
                    } else {
                        for n in names {
                            frame.remove(n.bound().0);
                        }
                        Flow::On
                    }
                }
                // A module that is there may still lack the name.
                StmtKind::ImportFrom { module, .. } => match resolve(module, &self.file.name, is_package(self.file)) {
                    Some(m) if (self.world.missing)(&m) => Flow::NoModule,
                    _ => Flow::Unknown,
                },
                StmtKind::Assign { targets, value } => {
                    let loaded = here.imports_by_name(value);
                    let result = here.eval(value);
                    if loaded.as_deref().is_some_and(|m| (self.world.missing)(m)) {
                        Flow::NoModule
                    } else if loaded.is_none() && result.is_none() {
                        Flow::Unknown
                    } else {
                        let mut flow = Flow::On;
                        for t in targets {
                            match &t.kind {
                                ExprKind::Name(n) => {
                                    frame.insert(n.clone(), result.clone());
                                }
                                _ => flow = Flow::Unknown,
                            }
                        }
                        flow
                    }
                }
                StmtKind::Return(None) => Flow::Return(Val::None),
                StmtKind::Return(Some(e)) => match here.imports_by_name(e) {
                    Some(m) if (self.world.missing)(&m) => Flow::NoModule,
                    _ => here.eval(e).map_or(Flow::Unknown, Flow::Return),
                },
                StmtKind::If { test, body, orelse, .. } => match here.truth(test) {
                    Some(true) => self.run(body, frame),
                    Some(false) => self.run(orelse, frame),
                    None => Flow::Unknown,
                },
                StmtKind::Try { body, handlers, orelse, finalbody } if finalbody.is_empty() => match self.run(body, frame) {
                    Flow::NoModule => {
                        // The first that is not just for other errors this
                        // knows: one it does not know could be the one.
                        let first = handlers.iter().map(|h| (h, caught_by(h))).find(|(_, g)| g.import_error || !(g.attribute_error || g.name_error));
                        match first {
                            Some((h, g)) if g.import_error => self.run(&h.body, frame),
                            Some(_) => Flow::Unknown,
                            None => Flow::NoModule,
                        }
                    }
                    Flow::On => self.run(orelse, frame),
                    other => other,
                },
                _ => Flow::Unknown,
            };
            if !matches!(flow, Flow::On) {
                return flow;
            }
        }
        Flow::On
    }

    /// Whether [test] is true or false in the keyboard, when that can be known.
    pub fn truth(&self, test: &Expr) -> Option<bool> {
        self.eval(test).map(|v| v.truthy())
    }
}

/// Whether [body] has a `yield` or an `await` in it.
fn yields(body: &[Stmt]) -> bool {
    let mut found = false;
    wm_python_tooling::ast::walk_stmts(body, &mut |s| {
        for e in wm_python_tooling::ast::stmt_exprs(s) {
            wm_python_tooling::ast::walk_expr(e, &mut |x| found |= matches!(x.kind, ExprKind::Prefixed { .. }));
        }
    });
    found
}

/// What the handler [h] catches.
fn caught_by(h: &Handler) -> Guard {
    let mut g = Guard::default();
    g.add(std::slice::from_ref(h));
    g
}

fn number(text: &str) -> Option<Val> {
    let t = text.replace('_', "").to_ascii_lowercase();
    let v = if let Some(h) = t.strip_prefix("0x") {
        i64::from_str_radix(h, 16).ok()?
    } else if let Some(o) = t.strip_prefix("0o") {
        i64::from_str_radix(o, 8).ok()?
    } else if let Some(b) = t.strip_prefix("0b") {
        i64::from_str_radix(b, 2).ok()?
    } else {
        t.parse::<i64>().ok()?
    };
    Some(Val::Int(v))
}

/// The span from the first statement of [block] to the end of the last.
fn block_span(block: &[Stmt]) -> Option<Span> {
    Some(Span::new(block.first()?.span.start, block.last()?.span.end))
}

/// Whether a `try`'s body gets through in the keyboard: `Some(true)` when
/// it only imports what is there, `Some(false)` when an import in it fails
/// and an `except ImportError:` takes over, `None` when that cannot be known.
pub(crate) type TryOutcome<'a> = dyn FnMut(&ModFile, &Stmt) -> Option<bool> + 'a;

/// What each name holds so far at a module's top level: a value, or `None`
/// once it could hold more than one.
pub(crate) type State = HashMap<String, Option<Val>>;

/// The constants each module sets at its top level, along the branches the
/// keyboard takes. A name set differently by branches that cannot be worked
/// out keeps what they agree on (two false values stay false); one set in a
/// loop, or in a `try` whose outcome is unknown, is not a constant.
pub(crate) fn constants(world: World, outcome: &mut TryOutcome) -> Consts {
    let mut consts: Consts = HashMap::new();
    // Each round can read what the round before found in other modules.
    for _ in 0..4 {
        let mut next: Consts = HashMap::new();
        for file in &world.program.files {
            let eval = Eval { file, world, consts: &consts, local: None, frame: None, depth: 0 };
            let mut state = State::new();
            collect_consts(&eval, file.source.body(), &mut state, outcome);
            next.insert(file.name.clone(), state.into_iter().filter_map(|(k, v)| Some((k, v?))).collect());
        }
        if next == consts {
            break;
        }
        consts = next;
    }
    consts
}

fn collect_consts(base: &Eval, body: &[Stmt], state: &mut State, outcome: &mut TryOutcome) {
    // An evaluator that reads the module's names as they stand now.
    fn at<'c>(base: &Eval<'c>, state: &'c State) -> Eval<'c> {
        Eval { local: Some(state), ..*base }
    }
    for s in body {
        match &s.kind {
            StmtKind::Assign { targets, value } => {
                let v = at(base, state).eval(value);
                for t in targets {
                    if let ExprKind::Name(n) = &t.kind {
                        state.insert(n.clone(), v.clone());
                    }
                }
            }
            StmtKind::AnnAssign { target, value: Some(value), .. } => {
                if let ExprKind::Name(n) = &target.kind {
                    let v = at(base, state).eval(value);
                    state.insert(n.clone(), v);
                }
            }
            StmtKind::AugAssign { target, .. } => {
                if let ExprKind::Name(n) = &target.kind {
                    state.insert(n.clone(), None);
                }
            }
            StmtKind::If { test, body, orelse, .. } => {
                let truth = at(base, state).truth(test);
                match truth {
                    Some(true) => collect_consts(base, body, state, outcome),
                    Some(false) => collect_consts(base, orelse, state, outcome),
                    None => {
                        let mut a = state.clone();
                        refine(&mut a, test, true);
                        collect_consts(base, body, &mut a, outcome);
                        let mut b = state.clone();
                        refine(&mut b, test, false);
                        collect_consts(base, orelse, &mut b, outcome);
                        *state = merge(a, b);
                    }
                }
            }
            StmtKind::Try { body, handlers, orelse, finalbody } => match outcome(base.file, s) {
                Some(true) => {
                    collect_consts(base, body, state, outcome);
                    collect_consts(base, orelse, state, outcome);
                    collect_consts(base, finalbody, state, outcome);
                }
                Some(false) if handlers.len() == 1 => {
                    collect_consts(base, &handlers[0].body, state, outcome);
                    collect_consts(base, finalbody, state, outcome);
                }
                _ => spoil(std::slice::from_ref(s), state),
            },
            StmtKind::For { .. } | StmtKind::While { .. } => spoil(std::slice::from_ref(s), state),
            _ => {}
        }
    }
}

/// What taking a branch says about a bare name its test reads: `if X:` means
/// X was true inside, false in the `else`.
fn refine(state: &mut State, test: &Expr, truth: bool) {
    match &test.kind {
        ExprKind::Name(n) => {
            if !matches!(state.get(n), Some(Some(_))) {
                state.insert(n.clone(), Some(Val::Bool(truth)));
            }
        }
        ExprKind::Unary { op: "not", operand } => refine(state, operand, !truth),
        _ => {}
    }
}

/// Two branches joined: a name keeps a value both give, or a truth both agree on.
fn merge(a: State, b: State) -> State {
    let keys: HashSet<String> = a.keys().chain(b.keys()).cloned().collect();
    keys.into_iter()
        .map(|k| {
            let v = match (a.get(&k), b.get(&k)) {
                (Some(Some(x)), Some(Some(y))) if x == y => Some(x.clone()),
                (Some(Some(x)), Some(Some(y))) if x.truthy() == y.truthy() => Some(Val::Bool(x.truthy())),
                _ => None,
            };
            (k, v)
        })
        .collect()
}

/// Every name [body] assigns, nested blocks included, now holds anything.
fn spoil(body: &[Stmt], state: &mut State) {
    wm_python_tooling::ast::walk_stmts(body, &mut |s| {
        let targets: Vec<&Expr> = match &s.kind {
            StmtKind::Assign { targets, .. } => targets.iter().collect(),
            StmtKind::AnnAssign { target, .. } | StmtKind::AugAssign { target, .. } | StmtKind::For { target, .. } => vec![target],
            _ => Vec::new(),
        };
        for t in targets {
            if let ExprKind::Name(n) = &t.kind {
                state.insert(n.clone(), None);
            }
        }
    });
}

/// The blocks of [file] that never run in the keyboard: the branches it does
/// not take, the handlers of a `try` whose body gets through, and the `else`
/// of one whose body cannot ([TryOutcome]).
pub(crate) fn dead_regions(eval: &Eval, outcome: &mut TryOutcome) -> Vec<Span> {
    let mut out = Vec::new();
    walk_dead(eval, eval.file.source.body(), outcome, &mut out);
    // `object() if sys.version_info < (3, 15) else builtins.sentinel("x")`
    wm_python_tooling::ast::walk_stmts(eval.file.source.body(), &mut |s| {
        for e in wm_python_tooling::ast::stmt_exprs(s) {
            wm_python_tooling::ast::walk_expr(e, &mut |x| {
                if let ExprKind::Ternary { body, test, orelse } = &x.kind {
                    match eval.truth(test) {
                        Some(true) => out.push(orelse.span),
                        Some(false) => out.push(body.span),
                        None => {}
                    }
                }
            });
        }
    });
    out
}

fn walk_dead(eval: &Eval, body: &[Stmt], outcome: &mut TryOutcome, out: &mut Vec<Span>) {
    for s in body {
        match &s.kind {
            StmtKind::If { test, body, orelse, .. } => match eval.truth(test) {
                Some(true) => {
                    out.extend(block_span(orelse));
                    walk_dead(eval, body, outcome, out);
                }
                Some(false) => {
                    out.extend(block_span(body));
                    walk_dead(eval, orelse, outcome, out);
                }
                None => {
                    walk_dead(eval, body, outcome, out);
                    walk_dead(eval, orelse, outcome, out);
                }
            },
            StmtKind::Try { body, handlers, orelse, finalbody } => {
                let through = outcome(eval.file, s);
                walk_dead(eval, body, outcome, out);
                if through == Some(true) {
                    out.extend(handlers.iter().filter_map(|h| block_span(&h.body)));
                } else {
                    for h in handlers {
                        walk_dead(eval, &h.body, outcome, out);
                    }
                }
                if through == Some(false) {
                    out.extend(block_span(orelse));
                } else {
                    walk_dead(eval, orelse, outcome, out);
                }
                walk_dead(eval, finalbody, outcome, out);
            }
            _ => {
                for b in wm_python_tooling::ast::stmt_blocks(s) {
                    walk_dead(eval, b, outcome, out);
                }
            }
        }
    }
}

/// How a module of the package comes to be loaded.
#[derive(Clone, Copy, Debug, PartialEq, Eq, PartialOrd, Ord)]
pub(crate) enum Load {
    /// Only code that never runs in the keyboard imports it.
    Never,
    /// Only under `try: ... except ImportError:`, so an import error in it is caught.
    Caught,
    /// Only when code that needs it runs.
    Lazy,
    /// Only when the plugin imports it by name: a public module the package
    /// itself never imports (`urllib3.contrib.pyopenssl`).
    Direct,
    /// When the package loads.
    Eager,
}

/// Module path parts that mark a part of a package nobody imports by itself
/// in a plugin: its tests and its command line.
const ASIDE: &[&str] = &["test", "tests", "testing", "conftest", "cli", "__main__", "benchmarks", "examples", "scripts", "docs"];

/// Modules only Windows or macOS has: a module that needs one of them when
/// it loads is for that system.
const OTHER_SYSTEMS: &[&str] = &[
    "winreg", "_winreg", "msvcrt", "_winapi", "nt", "winsound", "_overlapped", "win32api", "win32con", "win32file",
    "pywintypes", "pythoncom", "_scproxy", "objc", "Foundation", "AppKit",
];

/// The [Load] of each file of [program], by index. [dead] is each file's dead regions.
pub(crate) fn load_modes(program: &Program, dead: &[Vec<Span>]) -> Vec<Load> {
    let n = program.files.len();
    // (importer, imported, the import is in a function, it is under `except ImportError`)
    let mut edges: Vec<(usize, usize, bool, bool)> = Vec::new();
    let mut imported = vec![false; n];
    // For another system: needs one of OTHER_SYSTEMS, or a module that is, the moment it loads.
    let mut other_system = vec![false; n];
    let mut needs: Vec<(usize, usize)> = Vec::new();
    // Takes Windows' types from ctypes the moment it loads. Other systems
    // have them too, so this alone does not keep a module that is used from loading.
    let mut windows_types = vec![false; n];
    for (i, file) in program.files.iter().enumerate() {
        for imp in &file.imports {
            let loads_all = file.loads(imp, &|m| program.exists(m));
            let never = imp.type_checking || imp.main_only || dead[i].iter().any(|d| d.contains(imp.span.start));
            let lazy = imp.in_function || imp.guard.import_error;
            let (in_function, caught) = (imp.in_function, imp.guard.import_error);
            // `from six.moves import winreg` takes the Windows module by another road.
            let takes_one = matches!(&imp.kind, ImportKind::From { names, .. } if names.iter().any(|b| OTHER_SYSTEMS.contains(&b.name.as_str())));
            if !never && !lazy && (takes_one || loads_all.iter().any(|m| OTHER_SYSTEMS.contains(&m.as_str()))) {
                other_system[i] = true;
            }
            let windows_names = matches!(&imp.kind, ImportKind::From { module: Some(m), names, .. }
                if m == "ctypes" && names.iter().any(|b| matches!(b.name.as_str(), "wintypes" | "windll" | "WinDLL" | "WinError")));
            if !never && !lazy && (windows_names || loads_all.iter().any(|m| m == "ctypes.wintypes")) {
                windows_types[i] = true;
            }
            let loads: Vec<usize> = loads_all.iter().filter_map(|m| program.by_name.get(m).copied()).filter(|&j| j != i).collect();
            for j in loads {
                imported[j] = true;
                if !never {
                    edges.push((i, j, in_function, caught));
                    if !lazy {
                        needs.push((i, j));
                    }
                }
            }
        }
    }
    loop {
        let mut changed = false;
        for &(from, to) in &needs {
            if other_system[to] && !other_system[from] {
                other_system[from] = true;
                changed = true;
            }
        }
        if !changed {
            break;
        }
    }
    let public_root = program.files.iter().any(|f| !f.name.contains('.') && !f.name.starts_with('_'));
    let mut mode: Vec<Load> = program
        .files
        .iter()
        .enumerate()
        .map(|(i, f)| {
            let parts: Vec<&str> = f.name.split('.').collect();
            // The top of what one package puts in a namespace it shares
            // with others (`google.auth`): it loads as a top-level package does.
            let namespace_top = parts.len() > 1 && (1..parts.len()).all(|k| program.get(&parts[..k].join(".")).is_none());
            if parts.last() == Some(&"__main__") {
                Load::Never
            } else if namespace_top && !parts.iter().any(|p| p.starts_with('_') || ASIDE.contains(p)) {
                Load::Eager
            } else if parts.len() == 1 && f.name.starts_with('_') && !imported[i] && public_root {
                // A private shim beside the package (PyYAML's `_yaml`), for old code that imported it by that name.
                Load::Lazy
            } else if parts.len() == 1 {
                Load::Eager
            } else if imported[i] || windows_types[i] {
                // Nothing imports a Windows module by name: it is picked by `os.name` (shellingham's `nt`).
                Load::Never
            } else if parts.iter().skip(1).any(|p| p.starts_with('_') || ASIDE.contains(p)) {
                Load::Lazy
            } else {
                Load::Direct
            }
        })
        .collect();
    let fixed: Vec<bool> = program.files.iter().enumerate().map(|(i, f)| f.name.ends_with(".__main__") || f.name == "__main__" || other_system[i]).collect();
    for (i, m) in mode.iter_mut().enumerate() {
        if other_system[i] {
            *m = Load::Never;
        }
    }
    loop {
        let mut changed = false;
        for &(from, to, in_function, caught) in &edges {
            if fixed[to] {
                continue;
            }
            let reach = match (mode[from], in_function, caught) {
                (Load::Never, _, _) => Load::Never,
                // Called later: no `try` around the import's module load is there then.
                (_, true, _) => Load::Lazy,
                (from, false, true) => from.min(Load::Caught),
                (from, false, false) => from,
            };
            if reach > mode[to] {
                mode[to] = reach;
                changed = true;
            }
        }
        if !changed {
            break;
        }
    }
    mode
}
