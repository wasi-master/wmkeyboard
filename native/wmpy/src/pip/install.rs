//! Choosing releases, analysing them, and writing the chosen ones into a
//! plugin folder: what `install`, `update` and `check` share.
//!
//! Each requirement takes the newest release that fits everything asked of
//! that package so far. When a later requirement does not fit the release
//! chosen, resolution starts over with that requirement known from the start
//! (langsmith wants `uuid-utils<1.0`, after langchain-core took 1.3.0), and
//! the conflict is reported only when no release fits both. Packages already
//! in `wmpy.lock` that fit stay as they are unless the command is refreshing
//! them.

use std::collections::{BTreeMap, BTreeSet, HashSet, VecDeque};
use std::path::Path;

use super::dist::{self, Dist};
use super::index::{FileInfo, Index, Project};
use super::lock::{Entry, Lock};
use super::marker::Requirement;
use super::version::{Specifier, Version};

/// How many conflicts resolution starts over for.
const MAX_RESTARTS: usize = 24;

/// What each package has to fit besides what asks for it.
type Limits = BTreeMap<String, Specifier>;

/// Why resolution stopped.
enum Stop {
    /// A release already chosen does not fit a later requirement.
    Conflict { key: String, wanted: Specifier, message: String },
    /// No release fits both what asks for a package and its [Limits].
    Unsolved,
    Failed(String),
}

impl From<String> for Stop {
    fn from(message: String) -> Stop {
        Stop::Failed(message)
    }
}

/// An sdist this big next to compiled wheels is not worth fetching to learn it needs building.
const MAX_SDIST_PROBE: u64 = 10 << 20;

pub enum Source {
    New(Box<Dist>),
    Locked(Entry),
}

pub struct Pick {
    pub name: String,
    pub version: String,
    pub extras: Vec<String>,
    pub source: Source,
    /// Normalized names of the dependencies that apply.
    pub requires: Vec<String>,
    pub required_by: Vec<String>,
    pub requested: bool,
    /// The locked version this replaces.
    pub previous: Option<String>,
}

impl Pick {
    pub fn roots(&self) -> Vec<String> {
        match &self.source {
            Source::New(d) => d.roots.clone(),
            Source::Locked(e) => e.roots.clone(),
        }
    }
}

pub struct Resolver<'a> {
    pub index: &'a Index,
    pub lock: &'a Lock,
    /// Fetch these again even when the lock has a fitting version.
    pub fresh: HashSet<String>,
    pub all_fresh: bool,
    pub no_deps: bool,
    pub picks: BTreeMap<String, Pick>,
    pub notes: Vec<String>,
    /// Progress lines go to stderr unless quiet.
    pub quiet: bool,
}

impl Resolver<'_> {
    fn say(&self, line: &str) {
        if !self.quiet {
            eprintln!("{line}");
        }
    }

    pub fn resolve(&mut self, requested: Vec<Requirement>) -> Result<(), String> {
        let mut limits = Limits::new();
        // The first conflict is the one to report when nothing fits: later
        // ones come of working around it.
        let mut first: Option<String> = None;
        let noted = self.notes.len();
        for _ in 0..=MAX_RESTARTS {
            match self.attempt(&requested, &limits) {
                Ok(()) => return Ok(()),
                Err(Stop::Failed(e)) => return Err(e),
                Err(Stop::Unsolved) => break,
                Err(Stop::Conflict { key, wanted, message }) => {
                    let limit = limits.entry(key).or_default();
                    let new: Vec<_> = wanted.clauses.into_iter().filter(|c| !limit.clauses.contains(c)).collect();
                    let known = new.is_empty();
                    limit.clauses.extend(new);
                    first.get_or_insert(message);
                    if known {
                        break;
                    }
                    self.picks.clear();
                    self.notes.truncate(noted);
                }
            }
        }
        Err(first.unwrap_or_else(|| "the packages asked for need releases that do not fit together".into()))
    }

    /// One pass at choosing every release.
    fn attempt(&mut self, requested: &[Requirement], limits: &Limits) -> Result<(), Stop> {
        self.choose_all(requested.iter().map(|r| (r.clone(), None)).collect(), limits)?;
        while !self.no_deps {
            let more = self.brought();
            if more.is_empty() {
                break;
            }
            for (dep, parent, built_in) in &more {
                self.notes.push(format!("{parent} imports {dep}, which {built_in} brings with it on a computer, so it was added"));
                if let Some(p) = self.picks.get_mut(parent) {
                    p.requires.push(dep.clone());
                }
            }
            let mut queue = VecDeque::new();
            for (dep, parent, _) in more {
                queue.push_back((Requirement::parse(&dep)?, Some(parent)));
            }
            self.choose_all(queue, limits)?;
        }
        Ok(())
    }

    /// What the packages chosen cannot load without and did not ask for, as
    /// they count on the built-in requests or httpx bringing it
    /// ([wm_python_pip::brought_by]): `(project, the package, the built-in)`.
    fn brought(&self) -> Vec<(String, String, String)> {
        let mut out = Vec::new();
        for (key, pick) in &self.picks {
            let Source::New(d) = &pick.source else { continue };
            let wanted: Vec<(&str, &str)> = pick
                .requires
                .iter()
                .filter(|r| wm_python_pip::is_built_in(r))
                .flat_map(|b| wm_python_pip::brought_by(b).iter().map(move |dep| (*dep, b.as_str())))
                .filter(|(dep, _)| !pick.requires.iter().any(|r| r == dep))
                .collect();
            if wanted.is_empty() || d.modules.is_empty() {
                continue;
            }
            let beside: Vec<String> = self.picks.iter().filter(|(k, _)| *k != key).flat_map(|(_, p)| p.roots()).collect();
            let missing = analyse(d, &beside).cannot_load_without();
            let mut seen = BTreeSet::new();
            for (dep, built_in) in wanted {
                if missing.contains(dep) && seen.insert(dep) {
                    out.push((dep.to_string(), key.clone(), built_in.to_string()));
                }
            }
        }
        out
    }

    /// Chooses a release for everything in [queue], and for what those need.
    fn choose_all(&mut self, mut queue: VecDeque<(Requirement, Option<String>)>, limits: &Limits) -> Result<(), Stop> {
        while let Some((req, parent)) = queue.pop_front() {
            if let Some(url) = &req.url {
                return Err(Stop::Failed(format!("{} asks for a direct URL ({url}); wmpy installs from PyPI only", req.name)));
            }
            let key = req.key();
            let limit = limits.get(&key).cloned().unwrap_or_default();
            // requests, httpx: the keyboard's own, so nothing to fetch or lock.
            if wm_python_pip::is_built_in(&key) {
                let line = match &parent {
                    None => format!("{key} is built into WM Keyboard's plugins: `import {key}` works without installing it"),
                    Some(p) => format!("{p} needs {key}, which is built into WM Keyboard's plugins, so it was not installed"),
                };
                if !self.notes.contains(&line) {
                    self.notes.push(line);
                }
                continue;
            }
            if let Some(p) = self.picks.get_mut(&key) {
                if let Some(parent) = &parent {
                    if !p.required_by.contains(parent) {
                        p.required_by.push(parent.clone());
                    }
                } else {
                    p.requested = true;
                }
                let v = Version::parse(&p.version);
                if !req.specifier.is_empty() && !v.is_some_and(|v| req.specifier.contains(&v)) {
                    let who = parent.as_deref().unwrap_or("you");
                    let message = format!("{who} asks for {req}, but {} {} is already chosen{}", p.name, p.version, if p.required_by.is_empty() { String::new() } else { format!(" for {}", p.required_by.join(", ")) });
                    return Err(Stop::Conflict { key, wanted: req.specifier.clone(), message });
                }
                // New extras bring more dependencies.
                let added: Vec<String> = req.extras.iter().filter(|e| !p.extras.contains(e)).cloned().collect();
                if !added.is_empty() {
                    p.extras.extend(added.iter().cloned());
                    if let (Source::New(d), false) = (&p.source, self.no_deps) {
                        for r in &d.requires {
                            if !r.applies(&[]).unwrap_or(false) && r.applies(&added).unwrap_or(false) {
                                if !p.requires.contains(&r.key()) {
                                    p.requires.push(r.key());
                                }
                                queue.push_back((r.clone(), Some(key.clone())));
                            }
                        }
                    }
                }
                continue;
            }
            let fresh = self.all_fresh || self.fresh.contains(&key);
            if let (false, Some(entry)) = (fresh, self.lock.packages.get(&key)) {
                if Version::parse(&entry.version).is_some_and(|v| req.specifier.contains(&v) && limit.contains(&v)) {
                    if !self.no_deps {
                        for dep in &entry.requires {
                            if let Ok(r) = Requirement::parse(dep) {
                                queue.push_back((r, Some(key.clone())));
                            }
                        }
                    }
                    self.picks.insert(
                        key.clone(),
                        Pick {
                            name: key.clone(),
                            version: entry.version.clone(),
                            extras: req.extras.clone(),
                            requires: entry.requires.clone(),
                            required_by: parent.iter().cloned().collect(),
                            requested: parent.is_none(),
                            previous: None,
                            source: Source::Locked(entry.clone()),
                        },
                    );
                    continue;
                }
            }
            let mut pick = self.fetch(&req, &limit)?;
            if let (Source::New(d), Some(p)) = (&pick.source, &parent) {
                // Type hints are for editors, and so is what they need.
                if d.stubs {
                    let line = format!("{p} needs {}, which is only type hints for editors, so it was not installed", pick.name);
                    if !self.notes.contains(&line) {
                        self.notes.push(line);
                    }
                    continue;
                }
            }
            pick.required_by = parent.iter().cloned().collect();
            pick.requested = parent.is_none();
            pick.previous = self.lock.packages.get(&key).map(|e| e.version.clone()).filter(|v| *v != pick.version);
            if let (Source::New(d), false) = (&pick.source, self.no_deps) {
                for r in &d.requires {
                    match r.applies(&req.extras) {
                        Ok(true) => {
                            if !pick.requires.contains(&r.key()) {
                                pick.requires.push(r.key());
                            }
                            queue.push_back((r.clone(), Some(key.clone())));
                        }
                        Ok(false) => {}
                        Err(e) => self.notes.push(format!("{}: skipped a requirement whose marker could not be read ({e})", pick.name)),
                    }
                }
            }
            self.picks.insert(key, pick);
        }
        Ok(())
    }

    /// The newest release of [req] that fits it and [limit], downloaded and opened.
    fn fetch(&mut self, req: &Requirement, limit: &Specifier) -> Result<Pick, Stop> {
        self.say(&format!("looking up {}", req.name));
        let project = self.index.project(&req.name)?;
        if project.stale {
            self.notes.push(format!("{}: PyPI could not be reached, so the cached list of releases was used", project.name));
        }
        let mut spec = req.specifier.clone();
        spec.clauses.extend(limit.clauses.iter().cloned());
        let (raw, file, files) = match choose(&project, &spec) {
            Ok(x) => x,
            Err(_) if !limit.is_empty() => return Err(Stop::Unsolved),
            Err(e) => return Err(Stop::Failed(e)),
        };
        let key = req.key();
        let stand_in = if file.is_pure_wheel() { None } else { wm_python_pip::replacements::for_project(&key) };
        let dist = if let Some(r) = stand_in {
            // Compiled only, and the keyboard keeps a pure-Python stand-in for it.
            self.say(&format!("{} {raw} is compiled code: using the keyboard's pure-Python stand-in", project.name));
            dist::from_replacement(r, &project.name, &raw)
        } else if file.is_pure_wheel() {
            self.say(&format!("downloading {}", file.filename));
            let bytes = self.index.download(&file)?;
            dist::from_wheel(&bytes, &file.url, &file.sha256)?
        } else {
            let compiled: Vec<&FileInfo> = files.iter().filter(|f| f.is_wheel() && !f.is_pure_wheel()).collect();
            // The source archive, when it is small enough to look into and builds nothing.
            let mut from_source = None;
            if file.is_sdist() && (compiled.is_empty() || file.size <= MAX_SDIST_PROBE) {
                self.say(&format!("downloading {}", file.filename));
                let bytes = self.index.download(&file)?;
                let mut d = dist::from_sdist(&bytes, &file.filename, &file.url, &file.sha256)?;
                if !compiled.is_empty() && d.refused.is_none() {
                    d.notes.push(format!("{} also ships compiled wheels; their speedups are not used", project.name));
                }
                d.notes.push("dependencies read from a source archive can be incomplete".into());
                if d.refused.is_none() || compiled.is_empty() {
                    from_source = Some(d);
                }
            }
            match from_source {
                Some(d) => d,
                // Else the .py files of a compiled wheel, which may fall back to Python for what is compiled.
                None => match best_compiled(&compiled) {
                    Some(w) => {
                        self.say(&format!("downloading {}", w.filename));
                        let bytes = self.index.download(w)?;
                        let mut d = dist::from_wheel(&bytes, &w.url, &w.sha256)?;
                        d.leave_out_compiled(&w.filename);
                        d
                    }
                    None => Dist {
                        key: key.clone(),
                        name: project.name.clone(),
                        version: raw.clone(),
                        source: file.url.clone(),
                        sha256: file.sha256.clone(),
                        refused: Some(match compiled.first() {
                            Some(w) => format!(
                                "it has no pure-Python wheel (only {} built for particular platforms, such as {}, each over {} MB), and its source archive needs building",
                                compiled.len(),
                                w.filename,
                                MAX_COMPILED_WHEEL >> 20
                            ),
                            None => "its source archive needs building, and it has no wheels".into(),
                        }),
                        ..Default::default()
                    },
                },
            }
        };
        let mut dist = dist;
        // Small fixes kept for popular packages (wm_python_pip::patches).
        let patched = wm_python_pip::patches::apply(&key, &mut dist.modules);
        dist.notes.extend(patched);
        if dist.version.is_empty() {
            dist.version = raw.clone();
        }
        if dist.name.is_empty() {
            dist.name = project.name.clone();
        }
        Ok(Pick {
            name: dist.name.clone(),
            version: dist.version.clone(),
            extras: req.extras.clone(),
            requires: Vec::new(),
            required_by: Vec::new(),
            requested: false,
            previous: None,
            source: Source::New(Box::new(dist)),
        })
    }
}

/// The biggest compiled wheel looked into for its `.py` files: past this it
/// is mostly compiled code (torch, numpy), and the download is not worth it.
const MAX_COMPILED_WHEEL: u64 = 24 << 20;

/// The compiled wheel whose `.py` files to take: a Linux build for the
/// keyboard's Python version if there is one, as its Python reads like that.
fn best_compiled<'a>(wheels: &[&'a FileInfo]) -> Option<&'a FileInfo> {
    let (major, minor, _) = wm_python_pip::python_version();
    let tag = format!("-cp{major}{minor}-");
    let score = |f: &FileInfo| {
        let n = f.filename.to_ascii_lowercase();
        let platform = if n.contains("linux") && n.contains("x86_64") { 3 } else if n.contains("linux") { 2 } else if n.contains("macosx") { 1 } else { 0 };
        let python = if n.contains(&tag) || n.contains("abi3") { 1 } else { 0 };
        platform * 2 + python
    };
    wheels.iter().copied().filter(|f| f.size == 0 || f.size <= MAX_COMPILED_WHEEL).max_by_key(|f| score(f))
}

/// The newest release fitting [spec] with a usable file: a pure wheel if
/// there is one, else the sdist, else a wheel built for a platform. Pre-releases only when the specifier names
/// one, or nothing else fits.
pub fn choose(project: &Project, spec: &Specifier) -> Result<(String, FileInfo, Vec<FileInfo>), String> {
    let pinned = spec.clauses.iter().any(|c| c.op == "==" || c.op == "===");
    for allow_pre in [spec.mentions_pre(), true] {
        for (v, raw, files) in &project.releases {
            if !spec.contains(v) || (v.is_pre() && !allow_pre) {
                continue;
            }
            let usable: Vec<FileInfo> = files.iter().filter(|f| (!f.yanked || pinned) && f.fits_python()).cloned().collect();
            if let Some(w) = usable.iter().find(|f| f.is_pure_wheel()) {
                return Ok((raw.clone(), w.clone(), usable.clone()));
            }
            if let Some(s) = usable.iter().find(|f| f.is_sdist()) {
                return Ok((raw.clone(), s.clone(), usable.clone()));
            }
            if let Some(w) = usable.iter().find(|f| f.is_wheel()) {
                return Ok((raw.clone(), w.clone(), usable.clone()));
            }
        }
        if allow_pre {
            break;
        }
    }
    let what = if spec.is_empty() { String::new() } else { format!(" matching {spec}") };
    Err(format!("{} has no release{what} that Python {} can install", project.name, super::marker::python_version().0))
}

/// The analysis of a new package. [beside] is the top-level names everything
/// else in the plugin takes: one the package also takes is a namespace they
/// share (`google`).
pub fn analyse(dist: &Dist, beside: &[String]) -> wm_python_pip::Report {
    let mut available = beside.to_vec();
    available.sort();
    available.dedup();
    let opts = wm_python_pip::AnalyseOptions { package: dist.name.clone(), available, compiled: dist.compiled.clone() };
    wm_python_pip::analyse(&dist.analysis_files(), &opts)
}

/// Top-level names the plugin's own files take (not the vendored ones).
pub fn own_roots(dir: &Path, lock: &Lock) -> BTreeSet<String> {
    let vendored: BTreeSet<String> = lock.packages.values().flat_map(|e| e.files.iter().cloned()).collect();
    let mut out = BTreeSet::new();
    for f in crate::project::files(dir) {
        if !f.ends_with(".py") || vendored.contains(&f) || wm_python_tooling::manifest::is_dev_file(&f) {
            continue;
        }
        let first = f.split('/').next().unwrap_or(&f);
        out.insert(first.trim_end_matches(".py").to_string());
    }
    out
}

/// The path a licence file of [key] gets in the plugin folder.
pub fn license_path(key: &str, file: &str) -> String {
    format!("licenses/{key}/{file}")
}

/// Writes [dist] into [dir], first removing what [old] put there that the new
/// files do not replace. Returns the files it wrote, sorted.
pub fn write(dir: &Path, dist: &Dist, old: Option<&Entry>, keep: &BTreeSet<String>) -> Result<Vec<String>, String> {
    let mut files: Vec<String> = Vec::new();
    for (path, text) in &dist.modules {
        if !wm_python_pip::is_importable_path(path) {
            continue;
        }
        files.push(path.clone());
        let target = dir.join(path);
        std::fs::create_dir_all(target.parent().expect("parent")).map_err(|e| format!("{}: {e}", target.display()))?;
        std::fs::write(&target, text).map_err(|e| format!("{}: {e}", target.display()))?;
    }
    for (name, bytes) in &dist.licenses {
        let rel = license_path(&dist.key, name);
        let target = dir.join(&rel);
        std::fs::create_dir_all(target.parent().expect("parent")).map_err(|e| format!("{}: {e}", target.display()))?;
        std::fs::write(&target, bytes).map_err(|e| format!("{}: {e}", target.display()))?;
        files.push(rel);
    }
    files.sort();
    if let Some(old) = old {
        let new: BTreeSet<&String> = files.iter().collect();
        let stale: Vec<String> = old.files.iter().filter(|f| !new.contains(f) && !keep.contains(*f)).cloned().collect();
        remove_files(dir, &stale);
    }
    Ok(files)
}

/// Deletes [files] (paths inside [dir] only), then the folders they leave empty.
pub fn remove_files(dir: &Path, files: &[String]) {
    let mut folders = BTreeSet::new();
    for f in files {
        let Ok(path) = crate::project::inside(dir, f) else { continue };
        let _ = std::fs::remove_file(&path);
        let mut p = Path::new(f).parent();
        while let Some(parent) = p.filter(|p| !p.as_os_str().is_empty()) {
            folders.insert(parent.to_path_buf());
            p = parent.parent();
        }
    }
    // Deepest first; remove_dir refuses folders that still hold something.
    let mut folders: Vec<_> = folders.into_iter().collect();
    folders.sort_by_key(|f| std::cmp::Reverse(f.components().count()));
    for f in folders {
        let _ = std::fs::remove_dir(dir.join(f));
    }
}
