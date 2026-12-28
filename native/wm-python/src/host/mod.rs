//! The plugin host: one [`Session`] per running plugin, driven entirely by
//! JSON so the JNI, wasm and CLI front ends stay thin.
//!
//! # Config (`Session::new`)
//!
//! ```text
//! { "id": "com.example.todo", "version": "3.0.0", "permissions": ["storage", "reminders"],
//!   "mode": "panel" | "action",
//!   "entry": "main.py",                            // the manifest's entry, named in errors; main.py when absent
//!   "storagePath": "/…/storage.json" | null,      // null or absent: in memory
//!   "remindersPath": "/…/reminders.json" | null,
//!   "limits": { "load": {"steps": 9000000, "millis": 3000}, "event": {…}, "render": {…}, "action": {…} } }
//! ```
//!
//! Every limit is optional; defaults are load 9M/3000 ms, event 6M/2000,
//! render 1.2M/500, action 9M/3000. Container (10,000 items) and string
//! (100,000 characters) caps are fixed.
//!
//! # Result (every call)
//!
//! ```text
//! { "ok": bool,
//!   "ui": {"root": [...], "repairs": [...]},       // render, event, and a panel load
//!   "value": string | null,                        // transform: null when it returned None; other values str()'d
//!   "error": {"kind": "compile"|"runtime"|"abort"|"no_render"|"no_transform"|"internal",
//!             "message": str, "line": int|null,
//!             "abort": "steps"|"deadline"|"cancelled"|"recursion"|"container"|"string"|null,
//!             "exception": str|null},             // absent when ok
//!   "log": [str, ...],                             // print() and wm.log lines, in order, each ≤ 512
//!   "inputs": [[id, text], ...],                   // wm.ui.set_input writes, panel only
//!   "remindersChanged": bool,
//!   "phases": [{"phase": "load"|"event"|"render"|"action", "steps": int, "stepsLimit": int,
//!               "elapsedMicros": int, "millisLimit": int}, ...] }
//! ```
//!
//! `error.message` is what a person reads: `ValueError: bad input`, or just
//! the text for a RuntimeError or an abort. `error.exception` is the Python
//! kind (`"ValueError"`; `"SystemExit"` for aborts). The widget JSON is
//! described in [`codec`].
//!
//! # Calls
//!
//! * `load(source)`: panel mode runs the top level (phase `load`), then
//!   renders (phase `render`). A plugin with no `render()` gets
//!   `no_render`. Action mode only checks that the source parses and keeps
//!   it; nothing runs until `transform`.
//! * `render()`: phase `render`.
//! * `event(json)`: `{"type", "id", "value"?, "index"?}` becomes the dict
//!   `on_event(e)` receives (when defined), then a render: phases
//!   `[event, render]`.
//! * `transform(text, action_id)`: calls `transform(text, action_id)`, or
//!   `transform(text)` when it takes fewer than two parameters. In action
//!   mode every call starts a fresh interpreter and loading the source shares
//!   the one `action` allowance with the call. Missing → `no_transform`.
//! * `preview(request, data)` / `thumbnail(request, data)` (API 5): a file
//!   preview or grid thumbnail from the plugin's `@plugin.preview(id)` or
//!   `@plugin.thumbnail(id)` function, in a fresh interpreter whose strings
//!   may reach 16M characters. [request] is `{"id", "name", "extension",
//!   "mime", "size", "modified", "truncated"}` and [data] the file's first
//!   bytes. A preview answers `ui` (the tree as [`codec::encode_preview`]
//!   finishes it); a thumbnail answers `value`, the picture's bytes in base64,
//!   or null. A missing function → `no_preview`. Phases `preview` and
//!   `thumbnail`, defaults 20M/5000 and 3M/1500.
//! * `cancel_handle()`: an `Arc<AtomicBool>` to hold outside any lock; set it
//!   from any thread to stop the call in flight. Each call clears it when it
//!   starts.
//!
//! Scripts run on the calling thread, which needs a large stack (8 MB is
//! safe for 300 nested calls in debug builds; release needs about 2 MB).

pub mod api;
pub mod codec;
pub mod files;
pub mod formats;
pub mod v5;

use std::cell::RefCell;
use std::path::PathBuf;
use std::rc::Rc;
use std::sync::atomic::{AtomicBool, Ordering};
use std::sync::Arc;

use serde_json::{json, Value as Json};

use crate::interp::{compile, CheckError, Clock, Limits, Program, PyError, Runtime, SystemClock, Value, STANDARD_MODULES};
use api::{HostState, PluginInfo};
use files::{Quota, Reminders, Storage};
pub use v5::Bridge;

/// One phase's allowance.
#[derive(Clone, Copy, Debug, PartialEq, Eq)]
pub struct PhaseLimit {
    pub steps: u64,
    pub millis: u64,
}

#[derive(Clone, Copy, Debug, PartialEq, Eq)]
pub struct PhaseLimits {
    pub load: PhaseLimit,
    pub event: PhaseLimit,
    pub render: PhaseLimit,
    pub action: PhaseLimit,
    pub preview: PhaseLimit,
    pub thumbnail: PhaseLimit,
}

impl Default for PhaseLimits {
    fn default() -> Self {
        PhaseLimits {
            load: PhaseLimit { steps: 9_000_000, millis: 3_000 },
            event: PhaseLimit { steps: 6_000_000, millis: 2_000 },
            render: PhaseLimit { steps: 1_200_000, millis: 500 },
            action: PhaseLimit { steps: 9_000_000, millis: 3_000 },
            preview: PhaseLimit { steps: 20_000_000, millis: 5_000 },
            thumbnail: PhaseLimit { steps: 3_000_000, millis: 1_500 },
        }
    }
}

/// A session's configuration, as `Session::new` reads it from JSON.
#[derive(Clone, Debug, PartialEq, Eq)]
pub struct SessionConfig {
    pub info: PluginInfo,
    pub storage_path: Option<PathBuf>,
    pub reminders_path: Option<PathBuf>,
    pub limits: PhaseLimits,
    /// The manifest's `apiVersion`: 5 runs the plugin against the `wm`
    /// package ([`v5`]); anything lower keeps the API 4 globals.
    pub api: i64,
    pub extras: v5::Extras,
    /// The file the plugin's source comes from, as errors and tracebacks name it.
    pub entry: String,
}

impl SessionConfig {
    pub fn is_v5(&self) -> bool {
        self.api >= v5::API_VERSION
    }
}

impl SessionConfig {
    pub fn from_json(text: &str) -> Result<SessionConfig, String> {
        let v: Json = serde_json::from_str(text).map_err(|e| format!("config is not JSON: {e}"))?;
        let s = |k: &str| v.get(k).and_then(Json::as_str).unwrap_or("").to_string();
        let mode = v.get("mode").and_then(Json::as_str).unwrap_or("panel");
        if mode != "panel" && mode != "action" {
            return Err(format!("unknown mode '{mode}'"));
        }
        let permissions = v
            .get("permissions")
            .and_then(Json::as_array)
            .map(|a| a.iter().filter_map(Json::as_str).map(String::from).collect())
            .unwrap_or_default();
        let path = |k: &str| v.get(k).and_then(Json::as_str).filter(|p| !p.is_empty()).map(PathBuf::from);
        let mut limits = PhaseLimits::default();
        if let Some(l) = v.get("limits") {
            for (name, slot) in [
                ("load", &mut limits.load),
                ("event", &mut limits.event),
                ("render", &mut limits.render),
                ("action", &mut limits.action),
                ("preview", &mut limits.preview),
                ("thumbnail", &mut limits.thumbnail),
            ] {
                if let Some(p) = l.get(name) {
                    if let Some(steps) = p.get("steps").and_then(Json::as_u64) {
                        slot.steps = steps;
                    }
                    if let Some(millis) = p.get("millis").and_then(Json::as_u64) {
                        slot.millis = millis;
                    }
                }
            }
        }
        let api = v.get("apiVersion").and_then(Json::as_i64).unwrap_or(api::API_VERSION);
        let mut files = Vec::new();
        if let Some(Json::Object(f)) = v.get("files") {
            for (name, source) in f {
                if let Some(source) = source.as_str() {
                    files.push((name.clone(), source.to_string()));
                }
            }
        }
        let extras = v5::Extras {
            files,
            settings: v.get("settings").cloned().unwrap_or(Json::Null),
            context: v.get("context").cloned().unwrap_or(Json::Null),
            strings: v.get("strings").cloned().unwrap_or(Json::Null),
        };
        Ok(SessionConfig {
            info: PluginInfo { id: s("id"), version: s("version"), permissions, panel: mode == "panel" },
            storage_path: path("storagePath"),
            reminders_path: path("remindersPath"),
            limits,
            api,
            extras,
            entry: Some(s("entry")).filter(|e| !e.is_empty()).unwrap_or_else(|| "main.py".to_string()),
        })
    }
}

#[derive(Clone, Copy, Debug, PartialEq, Eq)]
enum Phase {
    Load,
    Event,
    Render,
    Action,
    Preview,
    Thumbnail,
}

impl Phase {
    fn name(self) -> &'static str {
        match self {
            Phase::Load => "load",
            Phase::Event => "event",
            Phase::Render => "render",
            Phase::Action => "action",
            Phase::Preview => "preview",
            Phase::Thumbnail => "thumbnail",
        }
    }
}

#[derive(Clone, Copy, Debug)]
struct Usage {
    phase: Phase,
    steps: u64,
    steps_limit: u64,
    elapsed_micros: u64,
    millis_limit: u64,
}

impl Usage {
    fn json(&self) -> Json {
        json!({
            "phase": self.phase.name(), "steps": self.steps, "stepsLimit": self.steps_limit,
            "elapsedMicros": self.elapsed_micros, "millisLimit": self.millis_limit,
        })
    }
}

/// What went wrong, in the result's terms.
enum Failure {
    Compile(PyError),
    Script(PyError),
    NoRender,
    NoTransform,
    NoPreview,
    Internal(String),
}

impl Failure {
    fn json(&self) -> Json {
        let py = |kind: &str, e: &PyError| {
            let body = if e.abort.is_some() || e.kind == "RuntimeError" {
                e.message.clone()
            } else {
                format!("{}: {}", e.kind, e.message)
            };
            let traceback: Vec<Json> =
                e.frames.iter().map(|f| json!({"file": f.file, "line": f.line, "function": f.function})).collect();
            // Where in the plugin's own files it went wrong: the innermost
            // frame that has a file, not a line inside the wm package.
            let (file, line) = match e.frames.iter().rev().find(|f| f.file.is_some()) {
                Some(f) => (f.file.clone(), f.line),
                None => (e.file.clone(), e.line),
            };
            json!({
                "kind": kind,
                "message": body,
                "line": line,
                "file": file,
                "traceback": traceback,
                "abort": e.abort.map(|a| a.wire()),
                "exception": e.kind,
            })
        };
        let plain = |kind: &str, message: &str| {
            json!({"kind": kind, "message": message, "line": null, "file": null, "traceback": [], "abort": null, "exception": null})
        };
        match self {
            Failure::Compile(e) => py("compile", e),
            Failure::Script(e) if e.is_abort() => py("abort", e),
            Failure::Script(e) => py("runtime", e),
            Failure::NoRender => plain("no_render", ""),
            Failure::NoTransform => plain("no_transform", ""),
            Failure::NoPreview => plain("no_preview", ""),
            Failure::Internal(m) => plain("internal", m),
        }
    }
}

/// A running plugin. See the module docs for the JSON contract.
pub struct Session {
    config: SessionConfig,
    bridge: v5::SharedBridge,
    /// What the latest API 5 render reported: timers, header commands, back.
    meta: Option<Json>,
    clock: Rc<dyn Clock>,
    cancel: Arc<AtomicBool>,
    rt: Option<Runtime>,
    state: Option<Rc<RefCell<HostState>>>,
    /// The files outlive any one interpreter (action mode starts a fresh one per call).
    files: Rc<RefCell<(Option<Storage>, Option<Reminders>)>>,
    source: Option<String>,
    /// [source] as `load` parsed it, for the first call that runs it. Later
    /// calls parse again: a program runs in one interpreter only.
    program: Option<Program>,
    phases: Vec<Usage>,
}

// SAFETY: every `Rc` a session holds (the runtime's values, the host state its
// closures share, the clock) was created by the session and never leaves it:
// every method takes and returns plain data (strings, the cancel `Arc`), and
// the clock arrives as a `Send` box. Moving the whole graph to another thread
// is therefore sound; a session is never used from two threads at once
// because every method takes `&mut self`.
unsafe impl Send for Session {}

impl Session {
    /// A session reading the system clock in UTC.
    pub fn new(config_json: &str) -> Result<Session, String> {
        Session::with_clock(config_json, Box::new(SystemClock::default()))
    }

    /// A session whose `time` module and reminders read [clock] (the user's zone, or a fixed clock in tests).
    pub fn with_clock(config_json: &str, clock: Box<dyn Clock + Send>) -> Result<Session, String> {
        let config = SessionConfig::from_json(config_json)?;
        let quota = if config.is_v5() { Quota::V5 } else { Quota::V4 };
        let mut storage = Storage::with_quota(config.storage_path.clone(), quota);
        // An in-memory store may start from `"storage": {"key": "value"}` in
        // the config: the web editor keeps a draft's data in localStorage.
        // A value over a quota is dropped, as reading storage.json drops it.
        if config.storage_path.is_none() {
            if let Ok(Json::Object(parsed)) = serde_json::from_str::<Json>(config_json) {
                if let Some(Json::Object(seed)) = parsed.get("storage") {
                    for (key, value) in seed {
                        if let Some(value) = value.as_str() {
                            let _ = storage.set(key, value);
                        }
                    }
                }
            }
        }
        let reminders = Reminders::new(config.reminders_path.clone());
        Ok(Session {
            config,
            bridge: Rc::new(RefCell::new(None)),
            meta: None,
            clock: Rc::from(clock as Box<dyn Clock>),
            cancel: Arc::new(AtomicBool::new(false)),
            rt: None,
            state: None,
            files: Rc::new(RefCell::new((Some(storage), Some(reminders)))),
            source: None,
            program: None,
            phases: Vec::new(),
        })
    }

    /// The plugin's store as `{"key": "value", ...}` in insertion order,
    /// between calls: what a host shows in a storage inspector.
    pub fn storage_json(&self) -> String {
        let read = |s: &Storage| {
            let mut out = serde_json::Map::new();
            for key in s.keys() {
                if let Some(value) = s.get(&key) {
                    out.insert(key, Json::String(value));
                }
            }
            Json::Object(out).to_string()
        };
        match &self.state {
            Some(state) => state.borrow().storage.as_ref().map(read),
            None => self.files.borrow().0.as_ref().map(read),
        }
        .unwrap_or_else(|| "{}".into())
    }

    /// Writes one key between calls, under the plugin's quotas.
    pub fn storage_set(&mut self, key: &str, value: &str) -> Result<(), String> {
        self.with_storage(|s| s.set(key, value)).unwrap_or(Ok(()))
    }

    pub fn storage_remove(&mut self, key: &str) {
        self.with_storage(|s| s.remove(key));
    }

    fn with_storage<R>(&mut self, f: impl FnOnce(&mut Storage) -> R) -> Option<R> {
        match &self.state {
            Some(state) => state.borrow_mut().storage.as_mut().map(f),
            None => self.files.borrow_mut().0.as_mut().map(f),
        }
    }

    pub fn config(&self) -> &SessionConfig {
        &self.config
    }

    /// Where API 5 host calls go until the next `set_bridge`. Front ends set
    /// one before each call that may run script code and clear it after.
    pub fn set_bridge(&mut self, bridge: Option<Bridge>) {
        *self.bridge.borrow_mut() = bridge;
    }

    /// Set from any thread to stop the call in flight.
    pub fn cancel_handle(&self) -> Arc<AtomicBool> {
        self.cancel.clone()
    }

    /// The latest phase's usage: `{"steps", "steps_limit", "elapsed_ms", "millis_limit"}`.
    pub fn usage(&self) -> String {
        match self.phases.last() {
            Some(u) => json!({
                "steps": u.steps, "steps_limit": u.steps_limit,
                "elapsed_ms": u.elapsed_micros / 1000, "millis_limit": u.millis_limit,
            }),
            None => json!({"steps": 0, "steps_limit": 0, "elapsed_ms": 0, "millis_limit": 0}),
        }
        .to_string()
    }

    fn fresh_runtime(&mut self) {
        self.fresh_runtime_with(Limits::default());
    }

    fn fresh_runtime_with(&mut self, limits: Limits) {
        // Give the files back from the previous interpreter's host state.
        self.reclaim_files();
        let mut rt = Runtime::with_clock(limits, STANDARD_MODULES, self.clock.clone());
        rt.set_cancel_handle(self.cancel.clone());
        let (storage, reminders) = {
            let mut f = self.files.borrow_mut();
            (f.0.take(), f.1.take())
        };
        let state = if self.config.is_v5() {
            v5::install(&mut rt, &self.config.info, &self.config.extras, storage, reminders, self.clock.clone(), self.bridge.clone())
        } else {
            api::install(&mut rt, &self.config.info, storage, reminders, self.clock.clone())
        };
        rt.set_module_file("__main__", &self.config.entry);
        self.meta = None;
        self.rt = Some(rt);
        self.state = Some(state);
    }

    fn reclaim_files(&mut self) {
        if let Some(state) = self.state.take() {
            let mut st = state.borrow_mut();
            let mut f = self.files.borrow_mut();
            if let Some(s) = st.storage.take() {
                f.0 = Some(s);
            }
            if let Some(r) = st.reminders.take() {
                f.1 = Some(r);
            }
        }
        self.rt = None;
    }

    fn begin(&mut self) {
        self.cancel.store(false, Ordering::SeqCst);
        self.phases.clear();
        if let Some(s) = &self.state {
            s.borrow_mut().begin_call();
        }
    }

    /// Run [f] under [limit] as one phase.
    fn phase<T>(&mut self, phase: Phase, limit: PhaseLimit, f: impl FnOnce(&mut Runtime) -> Result<T, PyError>) -> Result<T, PyError> {
        let started = self.clock.monotonic();
        let rt = self.rt.as_mut().expect("runtime");
        rt.set_step_limit(limit.steps);
        // Everything a phase runs spends one allowance.
        rt.reset_budget();
        rt.set_shared_budget(true);
        #[cfg(not(target_arch = "wasm32"))]
        rt.set_deadline(Some(std::time::Instant::now() + std::time::Duration::from_millis(limit.millis)));
        let r = f(rt);
        rt.set_shared_budget(false);
        #[cfg(not(target_arch = "wasm32"))]
        rt.set_deadline(None);
        let steps = rt.steps_used().min(limit.steps);
        let elapsed = ((self.clock.monotonic() - started).max(0.0) * 1e6) as u64;
        self.phases.push(Usage { phase, steps, steps_limit: limit.steps, elapsed_micros: elapsed, millis_limit: limit.millis });
        r
    }

    fn result(&self, outcome: Result<Option<Json>, Failure>, value: Option<Option<String>>) -> String {
        let mut out = serde_json::Map::new();
        out.insert("ok".into(), Json::Bool(outcome.is_ok()));
        match outcome {
            Ok(Some(ui)) => {
                out.insert("ui".into(), ui);
            }
            Ok(None) => {}
            Err(f) => {
                out.insert("error".into(), f.json());
            }
        }
        if let Some(v) = value {
            out.insert("value".into(), v.map(Json::String).unwrap_or(Json::Null));
        }
        let (log, inputs, changed, calls, needs) = match &self.state {
            Some(s) => {
                let s = s.borrow();
                (s.log.clone(), s.inputs.clone(), s.reminders_changed, s.calls.clone(), s.needs.clone())
            }
            None => (Vec::new(), Vec::new(), false, Vec::new(), Vec::new()),
        };
        if self.config.is_v5() {
            if let Some(meta) = &self.meta {
                out.insert("host".into(), meta.clone());
            }
            if !calls.is_empty() {
                out.insert("calls".into(), Json::Array(calls));
            }
            if !needs.is_empty() {
                out.insert("needs".into(), json!(needs));
            }
        }
        out.insert("log".into(), json!(log));
        out.insert("inputs".into(), Json::Array(inputs.into_iter().map(|(i, t)| json!([i, t])).collect()));
        out.insert("remindersChanged".into(), Json::Bool(changed));
        out.insert("phases".into(), Json::Array(self.phases.iter().map(Usage::json).collect()));
        Json::Object(out).to_string()
    }

    /// The plugin's own source as a program, an error naming the entry file.
    fn parse(&self, source: &str) -> Result<Program, PyError> {
        compile(source).map_err(|CheckError { message, kind, line }| {
            let mut e = PyError::at(message, &kind, line);
            e.file = Some(self.config.entry.clone());
            e
        })
    }

    /// The loaded source for a fresh interpreter: what `load` parsed the
    /// first time, parsed again after that.
    fn take_program(&mut self) -> Result<Program, PyError> {
        match self.program.take() {
            Some(program) => Ok(program),
            None => self.parse(self.source.as_deref().unwrap_or_default()),
        }
    }

    /// Load the plugin's source. See the module docs.
    pub fn load(&mut self, source: &str) -> String {
        self.begin();
        let program = match self.parse(source) {
            Ok(program) => program,
            Err(e) => return self.result(Err(Failure::Compile(e)), None),
        };
        self.source = Some(source.to_string());
        self.program = None;
        if !self.config.info.panel {
            self.program = Some(program);
            self.reclaim_files();
            return self.result(Ok(None), None);
        }
        self.fresh_runtime();
        let limit = self.config.limits.load;
        let v5 = self.config.is_v5();
        let r = self.phase(Phase::Load, limit, |rt| {
            if v5 {
                load_v5(rt, program)?;
                // The panel is opening: @plugin.on_open hooks run before the first draw.
                rt.call_member("wm._host", "dispatch", vec![Value::dict(vec![("type", Value::str("open"))])])?;
                Ok(())
            } else {
                rt.load_program(program)
            }
        });
        if let Err(e) = r {
            return self.result(Err(Failure::Script(e)), None);
        }
        let outcome = self.render_phase();
        self.result(outcome, None)
    }

    fn render_phase(&mut self) -> Result<Option<Json>, Failure> {
        if self.config.is_v5() {
            let limit = self.config.limits.render;
            let v = self.phase(Phase::Render, limit, |rt| rt.call_member("wm._host", "render", Vec::new())).map_err(Failure::Script)?;
            let items = v.as_items().unwrap_or_default();
            let tree = items.first().cloned().unwrap_or(Value::None);
            self.meta = items.get(1).map(|m| v5::to_json(m, 0));
            if tree.is_none() && self.meta.as_ref().is_some_and(|m| m.get("canBack") != Some(&Json::Bool(true))) {
                let has_render = self.rt.as_ref().is_some_and(|rt| rt.has_function("render"));
                if !has_render {
                    return Err(Failure::NoRender);
                }
            }
            return Ok(Some(codec::encode_v5(&tree)));
        }
        let has_render = self.rt.as_ref().is_some_and(|rt| rt.has_function("render"));
        if !has_render {
            return Err(Failure::NoRender);
        }
        let limit = self.config.limits.render;
        let v = self.phase(Phase::Render, limit, |rt| rt.call("render", Vec::new())).map_err(Failure::Script)?;
        Ok(Some(codec::encode(&v)))
    }

    /// Render the panel again.
    pub fn render(&mut self) -> String {
        self.begin();
        if self.rt.is_none() || !self.config.info.panel {
            return self.result(Err(Failure::Internal("render() needs a loaded panel session".into())), None);
        }
        let outcome = self.render_phase();
        self.result(outcome, None)
    }

    /// Hand a user action to `on_event`, then render.
    pub fn event(&mut self, event_json: &str) -> String {
        self.begin();
        if self.rt.is_none() || !self.config.info.panel {
            return self.result(Err(Failure::Internal("event() needs a loaded panel session".into())), None);
        }
        let v5 = self.config.is_v5();
        let event = match event_dict(event_json, v5) {
            Ok(e) => e,
            Err(m) => return self.result(Err(Failure::Internal(m)), None),
        };
        let limit = self.config.limits.event;
        if v5 {
            let kind = field_str(&event, "type");
            if let Some(s) = &self.state {
                s.borrow_mut().user_event = v5::USER_EVENTS.contains(&kind.as_str());
            }
            let r = self.phase(Phase::Event, limit, |rt| rt.call_member("wm._host", "dispatch", vec![event]).map(|_| ()));
            if let Some(s) = &self.state {
                s.borrow_mut().user_event = false;
            }
            if let Err(e) = r {
                return self.result(Err(Failure::Script(e)), None);
            }
            if kind == "close" {
                return self.result(Ok(None), None);
            }
            let outcome = self.render_phase();
            return self.result(outcome, None);
        }
        let has_handler = self.rt.as_ref().is_some_and(|rt| rt.has_function("on_event"));
        let r = self.phase(Phase::Event, limit, |rt| if has_handler { rt.call("on_event", vec![event]).map(|_| ()) } else { Ok(()) });
        if let Err(e) = r {
            return self.result(Err(Failure::Script(e)), None);
        }
        let outcome = self.render_phase();
        self.result(outcome, None)
    }

    /// Run the plugin's `transform` on a selection.
    pub fn transform(&mut self, text: &str, action_id: &str) -> String {
        self.begin();
        if self.source.is_none() {
            return self.result(Err(Failure::Internal("transform() before load()".into())), Some(None));
        }
        let limit = self.config.limits.action;
        // An action call starts from a fresh interpreter; an open panel's has run the script already.
        let program = if !self.config.info.panel {
            self.fresh_runtime();
            match self.take_program() {
                Ok(program) => Some(program),
                Err(e) => return self.result(Err(Failure::Compile(e)), Some(None)),
            }
        } else if self.rt.is_none() {
            return self.result(Err(Failure::Internal("transform() needs a loaded session".into())), Some(None));
        } else {
            None
        };
        let (text, action_id) = (text.to_string(), action_id.to_string());
        if self.config.is_v5() {
            let r = self.phase(Phase::Action, limit, |rt| {
                if let Some(program) = program {
                    load_v5(rt, program)?;
                }
                rt.call_member("wm._host", "transform", vec![Value::str(&text), Value::str(&action_id)])
            });
            return match r {
                Err(e) if e.kind == "NotImplementedError" && e.message == "no action" => self.result(Err(Failure::NoTransform), Some(None)),
                Err(e) => self.result(Err(Failure::Script(e)), Some(None)),
                Ok(Value::None) => self.result(Ok(None), Some(None)),
                Ok(v) => {
                    let s = v.as_str().map(String::from).unwrap_or_else(|| v.to_str());
                    self.result(Ok(None), Some(Some(s)))
                }
            };
        }
        let mut missing = false;
        // Loading and the call share the phase's one allowance.
        let r = self.phase(Phase::Action, limit, |rt| {
            if let Some(program) = program {
                rt.load_program(program)?;
            }
            let Some(params) = rt.parameters("transform") else {
                missing = true;
                return Ok(Value::None);
            };
            let args = if params.len() >= 2 { vec![Value::str(&text), Value::str(&action_id)] } else { vec![Value::str(&text)] };
            rt.call("transform", args)
        });
        match r {
            Err(e) => self.result(Err(Failure::Script(e)), Some(None)),
            Ok(_) if missing => self.result(Err(Failure::NoTransform), Some(None)),
            Ok(Value::None) => self.result(Ok(None), Some(None)),
            Ok(v) => {
                let s = v.as_str().map(String::from).unwrap_or_else(|| v.to_str());
                self.result(Ok(None), Some(Some(s)))
            }
        }
    }
}

impl Session {
    /// Draw a file preview. See the module docs.
    pub fn preview(&mut self, request_json: &str, data: &[u8]) -> String {
        self.preview_call(request_json, data, false)
    }

    /// Make a grid thumbnail. See the module docs.
    pub fn thumbnail(&mut self, request_json: &str, data: &[u8]) -> String {
        self.preview_call(request_json, data, true)
    }

    fn preview_call(&mut self, request_json: &str, data: &[u8], thumb: bool) -> String {
        self.begin();
        let value = if thumb { Some(None) } else { None };
        if self.source.is_none() {
            return self.result(Err(Failure::Internal("preview() before load()".into())), value);
        }
        if !self.config.is_v5() {
            return self.result(Err(Failure::Internal("file previews need apiVersion 5".into())), value);
        }
        let request: Json = match serde_json::from_str(request_json) {
            Ok(r @ Json::Object(_)) => r,
            _ => return self.result(Err(Failure::Internal("the preview request is not a JSON object".into())), value),
        };
        let id = request.get("id").and_then(Json::as_str).unwrap_or("").to_string();
        self.fresh_runtime_with(PREVIEW_LIMITS);
        let program = match self.take_program() {
            Ok(program) => program,
            Err(e) => return self.result(Err(Failure::Compile(e)), value),
        };
        if let Some(s) = &self.state {
            s.borrow_mut().preview = true;
        }
        let (phase, limit, entry) = if thumb {
            (Phase::Thumbnail, self.config.limits.thumbnail, "thumbnail")
        } else {
            (Phase::Preview, self.config.limits.preview, "preview")
        };
        let meta = json_to_value(&request);
        let bytes = Value::bytes(data);
        let r = self.phase(phase, limit, |rt| {
            load_v5(rt, program)?;
            rt.call_member("wm._host", entry, vec![Value::str(&id), meta, bytes])
        });
        if let Some(s) = &self.state {
            s.borrow_mut().preview = false;
        }
        let missing = |e: &PyError| e.kind == "NotImplementedError" && (e.message == format!("no preview {id}") || e.message == format!("no thumbnail {id}"));
        match r {
            Err(e) if missing(&e) => self.result(Err(Failure::NoPreview), value),
            Err(e) => self.result(Err(Failure::Script(e)), value),
            Ok(v) if thumb => match v {
                Value::Bytes(b) if b.len() > MAX_THUMBNAIL_BYTES => {
                    let e = PyError::new(format!("a thumbnail can be {} KB at most", MAX_THUMBNAIL_BYTES / 1024), "ValueError");
                    self.result(Err(Failure::Script(e)), value)
                }
                Value::Bytes(b) => {
                    use base64::Engine;
                    let text = base64::engine::general_purpose::STANDARD.encode(&b);
                    self.result(Ok(None), Some(Some(text)))
                }
                _ => self.result(Ok(None), Some(None)),
            },
            Ok(v) => self.result(Ok(Some(codec::encode_preview(&v))), None),
        }
    }
}

/// A preview reads whole files: strings and containers as big as one.
const PREVIEW_LIMITS: Limits = Limits { steps: 2_000_000, container_items: 200_000, string_length: 16 << 20 };
/// The largest picture a thumbnail may return.
pub const MAX_THUMBNAIL_BYTES: usize = 512 * 1024;

/// Run an API 5 plugin's top level after the `wm` package, then tell
/// `wm._host` which of its functions are `render`, `on_event` and `transform`.
fn load_v5(rt: &mut Runtime, program: Program) -> Result<(), PyError> {
    rt.import_module("wm._host")?;
    rt.load_program(program)?;
    let function = |rt: &Runtime, name: &str| match rt.get(name) {
        Some(v @ Value::Function(_)) => v,
        _ => Value::None,
    };
    let args = vec![function(rt, "render"), function(rt, "on_event"), function(rt, "transform")];
    rt.call_member("wm._host", "bind", args)?;
    Ok(())
}

fn field_str(d: &Value, key: &str) -> String {
    match d {
        Value::Dict(m) => m.borrow().get(&crate::interp::HKey::str(key)).and_then(|v| v.as_str().map(String::from)).unwrap_or_default(),
        _ => String::new(),
    }
}

/// The event as the dict `on_event` receives. API 4: `{"type", "id",
/// "value"?, "index"?}`; API 5 keeps every key.
fn event_dict(text: &str, all_keys: bool) -> Result<Value, String> {
    let v: Json = serde_json::from_str(text).map_err(|e| format!("event is not JSON: {e}"))?;
    let Json::Object(o) = v else { return Err("event is not a JSON object".into()) };
    if !o.get("type").is_some_and(Json::is_string) {
        return Err("event has no type".into());
    }
    if all_keys {
        return Ok(json_to_value(&Json::Object(o)));
    }
    let mut pairs = Vec::new();
    for key in ["type", "id", "value", "index"] {
        if let Some(x) = o.get(key) {
            pairs.push((key, json_to_value(x)));
        }
    }
    Ok(Value::dict(pairs))
}

/// JSON as a script value: objects as dicts in their own key order.
pub fn json_to_value(v: &Json) -> Value {
    match v {
        Json::Null => Value::None,
        Json::Bool(b) => Value::Bool(*b),
        Json::Number(n) => match n.as_i64() {
            Some(i) => Value::Int(i),
            None => Value::Float(n.as_f64().unwrap_or(0.0)),
        },
        Json::String(s) => Value::str(s),
        Json::Array(a) => Value::list(a.iter().map(json_to_value).collect()),
        Json::Object(o) => Value::dict(o.iter().map(|(k, v)| (k.as_str(), json_to_value(v))).collect()),
    }
}
