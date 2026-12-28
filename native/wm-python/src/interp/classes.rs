//! Additions to PyMini that give scripts classes: `class` statements,
//! instances and their attributes, methods, `property`, `staticmethod`,
//! `classmethod`, `super()`, operator methods (`__add__`, `__eq__`, `__len__`,
//! `__iter__` and the rest), exceptions defined as classes, `with`, and modules
//! written in Python (a plugin's own files, and the Python half of the
//! standard library).
//!
//! Nothing here reaches outside the interpreter. A class is a namespace of
//! values a script made; an instance is a dict of attributes with a class
//! beside it. The sandbox is still exactly as wide as the host functions.

use std::cell::RefCell;
use std::rc::Rc;

use super::ast::*;
use super::builtins::EXCEPTION_KINDS;
use super::error::{Exc, PyError, R};
use super::eval::{exception_matches, Env, Interp};
use super::fxhash::{name_map, NameMap};
use super::generators::iterator_object;
use super::parser::parse;
use super::value::*;

/// Nesting past which `repr` gives up, as the plain repr does.
const REPR_NESTING: u32 = 200;

/// Built-ins scripts cannot name, reached only through `super()`, `object`
/// or a property's `.setter`.
pub(crate) const HIDDEN_BASE_INIT: &str = "__base_init__";
pub(crate) const HIDDEN_OBJECT_SETATTR: &str = "__object_setattr__";
pub(crate) const HIDDEN_OBJECT_DELATTR: &str = "__object_delattr__";
pub(crate) const HIDDEN_OBJECT_EQ: &str = "__object_eq__";
pub(crate) const HIDDEN_OBJECT_NE: &str = "__object_ne__";
pub(crate) const HIDDEN_OBJECT_HASH: &str = "__object_hash__";
pub(crate) const HIDDEN_OBJECT_GETATTR: &str = "__object_getattr__";
pub(crate) const HIDDEN_DEFAULT_STR: &str = "__default_str__";
pub(crate) const HIDDEN_DEFAULT_REPR: &str = "__default_repr__";
pub(crate) const HIDDEN_PROPERTY_SETTER: &str = "__property_setter__";
pub(crate) const HIDDEN_PROPERTY_GETTER: &str = "__property_getter__";
pub(crate) const HIDDEN_OBJECT_NEW: &str = "__object_new__";
pub(crate) const HIDDEN_OBJECT_INIT_SUBCLASS: &str = "__object_init_subclass__";
pub(crate) const HIDDEN_TYPE_NEW: &str = "__type_new__";
pub(crate) const HIDDEN_TYPE_CALL: &str = "__type_call__";
pub(crate) const HIDDEN_TYPE_INIT: &str = "__type_init__";
/// `object.__reduce_ex__`, `__reduce__` and `__getstate__`, written in
/// Python in _builtins.py under these names.
pub(crate) const HIDDEN_OBJECT_REDUCE_EX: &str = "__object_reduce_ex__";
pub(crate) const HIDDEN_OBJECT_REDUCE: &str = "__object_reduce__";
pub(crate) const HIDDEN_OBJECT_GETSTATE: &str = "__object_getstate__";
/// `BaseException.add_note`, written in Python in _builtins.py.
pub(crate) const HIDDEN_EXCEPTION_ADD_NOTE: &str = "__exception_add_note__";
/// `f.__get__(obj)`: a function, or a builtin like `object.__setattr__`,
/// bound to [obj] as a method, as attribute lookup on an instance binds it.
pub(crate) const HIDDEN_FUNCTION_GET: &str = "__function_get__";

/// `__get__`, `__set__` and `__delete__` of a class deriving from property,
/// and `__get__` of one deriving from classmethod or staticmethod: what the
/// built-in descriptor the instance carries does.
pub(crate) const HIDDEN_PROPERTY_GET: &str = "__property_get__";
pub(crate) const HIDDEN_PROPERTY_SET: &str = "__property_set__";
pub(crate) const HIDDEN_PROPERTY_DELETE: &str = "__property_delete__";
pub(crate) const HIDDEN_CLASSMETHOD_GET: &str = "__classmethod_get__";
pub(crate) const HIDDEN_STATICMETHOD_GET: &str = "__staticmethod_get__";
/// `p.setter(f)` and `p.getter(f)` on a property subclass: another of its
/// class, `type(p)(fget, fset)`, as CPython makes it.
pub(crate) const HIDDEN_PROPERTY_REMAKE_SETTER: &str = "__property_remake_setter__";
pub(crate) const HIDDEN_PROPERTY_REMAKE_GETTER: &str = "__property_remake_getter__";

/// Where `__file__` puts the plugin's own modules, and the interpreter's.
pub(crate) const PLUGIN_ROOT: &str = "/plugin";
pub(crate) const LIBRARY_ROOT: &str = "/lib/python3.13";

/// `C.__subclasses__()`: the classes still alive that name [C] as a base.
pub(crate) const HIDDEN_SUBCLASSES: &str = "__type_subclasses__";

/// Which of the three [name] is, if any.
pub(crate) fn pickling_dunder(name: &str) -> Option<&'static str> {
    Some(match name {
        "__reduce_ex__" => HIDDEN_OBJECT_REDUCE_EX,
        "__reduce__" => HIDDEN_OBJECT_REDUCE,
        "__getstate__" => HIDDEN_OBJECT_GETSTATE,
        _ => return None,
    })
}

/// The forward and reflected method names for a binary operator.
fn operator_methods(op: BinOp) -> (&'static str, &'static str) {
    match op {
        BinOp::Add => ("__add__", "__radd__"),
        BinOp::Sub => ("__sub__", "__rsub__"),
        BinOp::Mul => ("__mul__", "__rmul__"),
        BinOp::Div => ("__truediv__", "__rtruediv__"),
        BinOp::FloorDiv => ("__floordiv__", "__rfloordiv__"),
        BinOp::Mod => ("__mod__", "__rmod__"),
        BinOp::Pow => ("__pow__", "__rpow__"),
        BinOp::BitAnd => ("__and__", "__rand__"),
        BinOp::BitOr => ("__or__", "__ror__"),
        BinOp::BitXor => ("__xor__", "__rxor__"),
        BinOp::LShift => ("__lshift__", "__rlshift__"),
        BinOp::RShift => ("__rshift__", "__rrshift__"),
        BinOp::MatMul => ("__matmul__", "__rmatmul__"),
    }
}

/// The in-place method `x op= y` asks for first.
pub(crate) fn inplace_method(op: BinOp) -> &'static str {
    match op {
        BinOp::Add => "__iadd__",
        BinOp::Sub => "__isub__",
        BinOp::Mul => "__imul__",
        BinOp::Div => "__itruediv__",
        BinOp::FloorDiv => "__ifloordiv__",
        BinOp::Mod => "__imod__",
        BinOp::Pow => "__ipow__",
        BinOp::BitAnd => "__iand__",
        BinOp::BitOr => "__ior__",
        BinOp::BitXor => "__ixor__",
        BinOp::LShift => "__ilshift__",
        BinOp::RShift => "__irshift__",
        BinOp::MatMul => "__imatmul__",
    }
}

fn is_not_implemented(v: &Value) -> bool {
    matches!(v, Value::Builtin(n) if n.as_ref() == "NotImplemented")
}

fn hidden(name: &str) -> Value {
    Value::Builtin(Rc::from(name))
}

/// What `dir(object)` lists: every object has these.
const OBJECT_NAMES: &[&str] = &[
    "__class__", "__delattr__", "__dir__", "__doc__", "__eq__", "__format__", "__ge__", "__getattribute__", "__getstate__",
    "__gt__", "__hash__", "__init__", "__init_subclass__", "__le__", "__lt__", "__ne__", "__new__", "__reduce__",
    "__reduce_ex__", "__repr__", "__setattr__", "__sizeof__", "__str__", "__subclasshook__",
];

fn object(o: Object) -> Value {
    Value::Object(Rc::new(o))
}

impl Interp {
    // MARK: - class statements

    #[inline(never)]
    pub(crate) fn exec_class(&mut self, def: &Rc<ClassDef>, bind: &Name, env: &Rc<Env>) -> R<()> {
        let mut decorators = Vec::with_capacity(def.decorators.len());
        for d in &def.decorators {
            decorators.push(self.eval(d, env)?);
        }
        let given = self.eval_items(&def.bases, env)?;
        // `class Names(List[str])`: a base that is not a class names the
        // ones it stands for through `__mro_entries__`, which sees every base
        // as written (PEP 560). The class then keeps those in `__orig_bases__`.
        let mut bases = Vec::with_capacity(given.len());
        let mut orig_bases = None;
        for v in &given {
            let entries = match v {
                Value::Class(_) => None,
                Value::Builtin(b) if super::builtins::is_type_name(b) => None,
                Value::Instance(_) => {
                    let all = orig_bases.get_or_insert_with(|| Value::tuple(given.clone())).clone();
                    self.dunder(v, "__mro_entries__", vec![all])?
                }
                // typing's `TypedDict` and `NamedTuple` are functions that carry one.
                _ => match self.optional_attribute(v, "__mro_entries__")? {
                    Some(hook) => {
                        let all = orig_bases.get_or_insert_with(|| Value::tuple(given.clone())).clone();
                        Some(self.call_value(&hook, vec![all], Vec::new())?)
                    }
                    None => None,
                },
            };
            match entries {
                Some(entries @ Value::Tuple(_)) => bases.extend(self.iterate(&entries)?),
                Some(_) => return Err(self.error("__mro_entries__ must return a tuple", "TypeError")),
                None => bases.push(v.clone()),
            }
        }
        let changed = bases.len() != given.len() || bases.iter().zip(&given).any(|(a, b)| !super::value::py_identical(a, b));
        let mut kwargs: Vec<(Rc<str>, Value)> = Vec::new();
        for (k, e) in &def.keywords {
            let v = self.eval(e, env)?;
            if k.as_ref() == "**" {
                for (key, item) in self.mapping_pairs(&v)? {
                    let HKey::Str(key) = key else {
                        return Err(self.error("keywords must be strings", "TypeError"));
                    };
                    kwargs.push((key, item));
                }
            } else {
                kwargs.push((k.clone(), v));
            }
        }
        let explicit = kwargs.iter().position(|(k, _)| k.as_ref() == "metaclass").map(|i| kwargs.remove(i).1);
        let scope = Env::new(Some(env.clone()));
        // As in Python, the body starts with `__module__`, the defining module's name.
        if let Some(module) = env.module().vars.borrow().get("__name__").cloned() {
            scope.define(&Rc::from("__module__"), module);
        }
        // A class in a class body is named through it: `Outer.Inner`.
        let outer = if env.parent.is_some() { env.vars.borrow().get("__qualname__").cloned() } else { None };
        let qualname = match outer {
            Some(Value::Str(o)) => Value::str(format!("{o}.{}", def.name)),
            _ => Value::Str(def.name.clone()),
        };
        scope.define(&Rc::from("__qualname__"), qualname);
        if let Value::Str(doc) = super::eval::docstring(&def.body) {
            scope.define(&Rc::from("__doc__"), Value::Str(doc));
        }
        self.exec_block(&def.body, &scope)?;
        let mut attrs = name_map(0);
        for (k, v) in scope.vars.borrow_mut().take_all() {
            attrs.insert(k, v);
        }
        if changed {
            attrs.insert(Rc::from("__orig_bases__"), Value::tuple(given));
        }
        // The metaclass named, or else the most derived of the bases' own.
        let meta = match explicit {
            Some(Value::Builtin(n)) if n.as_ref() == "type" => None,
            Some(m) => Some(m),
            None => self.derived_meta(None, &bases)?.map(Value::Class),
        };
        let mut value = match meta {
            None => self.make_class_with(def.name.clone(), &bases, attrs, None, kwargs)?,
            // `M(name, bases, namespace, **kwargs)`: the metaclass (or any callable) makes the class.
            Some(m) => {
                let ns = Value::dict(attrs.into_iter().collect());
                let args = vec![Value::Str(def.name.clone()), Value::tuple(bases), ns];
                self.call_value(&m, args, kwargs)?
            }
        };
        for d in decorators.iter().rev() {
            value = self.call_value(d, vec![value], Vec::new())?;
        }
        self.store_name(bind, value, env);
        Ok(())
    }

    /// The metaclass a class with these bases gets: [given] or the bases'
    /// own, whichever derives from all the others. None for plain `type`.
    pub(crate) fn derived_meta(&self, given: Option<Rc<Class>>, bases: &[Value]) -> R<Option<Rc<Class>>> {
        let mut winner = given;
        for b in bases {
            let Value::Class(c) = b else { continue };
            let Some(m) = &c.meta else { continue };
            winner = match winner {
                None => Some(m.clone()),
                Some(w) if w.is_subclass_of(m) => Some(w),
                Some(w) if m.is_subclass_of(&w) => Some(m.clone()),
                Some(_) => {
                    return Err(self.error(
                        "metaclass conflict: the metaclass of a derived class must be a (non-strict) subclass of the metaclasses of all its bases",
                        "TypeError",
                    ))
                }
            };
        }
        Ok(winner)
    }

    /// A class made by `type.__new__(meta, name, bases, attrs, **kwargs)`:
    /// a `class` statement, `type(name, bases, attrs)`, a metaclass's `super().__new__`.
    pub(crate) fn make_class_with(
        &mut self,
        name: Rc<str>,
        bases: &[Value],
        attrs: NameMap,
        meta: Option<Rc<Class>>,
        kwargs: Vec<(Rc<str>, Value)>,
    ) -> R<Value> {
        // `__qualname__` from the body becomes the class's own name, out of
        // its `__dict__`, as type.__new__ takes it (typing's protocol checks
        // read every name there).
        let mut attrs = attrs;
        if matches!(attrs.get("__qualname__"), Some(Value::Str(q)) if *q == name) {
            attrs.shift_remove("__qualname__");
        }
        let mut classes = Vec::with_capacity(bases.len());
        let mut root: Option<Rc<str>> = None;
        let mut is_type = false;
        let mut builtin: Option<Rc<str>> = None;
        let mut builtin_at_end = false;
        for b in bases {
            let base = match b {
                Value::Class(c) => c.builtin_base.clone(),
                Value::Builtin(n) if SUBCLASSABLE.contains(&n.as_ref()) => Some(n.clone()),
                _ => None,
            };
            if let Some(n) = base {
                match &builtin {
                    Some(have) if have != &n => {
                        return Err(self.error("multiple bases have instance lay-out conflict", "TypeError"));
                    }
                    _ => builtin = Some(n),
                }
            }
            match b {
                Value::Class(c) => {
                    // The most derived of the bases' built-in exceptions: ExceptionGroup's is Exception.
                    if let Some(r) = &c.exception_root {
                        if root.as_ref().is_none_or(|have| exception_matches(have, r)) {
                            root = Some(r.clone());
                        }
                    }
                    is_type |= c.is_type;
                    classes.push(c.clone());
                }
                Value::Builtin(n) if SUBCLASSABLE.contains(&n.as_ref()) => builtin_at_end = true,
                Value::Builtin(n) if n.as_ref() == "object" => {}
                Value::Builtin(n) if n.as_ref() == "type" => is_type = true,
                Value::Builtin(n) if EXCEPTION_KINDS.contains(&n.as_ref()) => {
                    if root.as_ref().is_none_or(|have| exception_matches(have, n)) {
                        root = Some(n.clone());
                    }
                }
                Value::Builtin(n) => return Err(self.error(format!("type '{n}' is not an acceptable base type"), "TypeError")),
                other => {
                    return Err(self.error(format!("a class can only derive from a class, not '{}'", other.type_name()), "TypeError"))
                }
            }
        }
        for (i, c) in classes.iter().enumerate() {
            if classes[..i].iter().any(|d| Rc::ptr_eq(c, d)) {
                return Err(self.error(format!("duplicate base class {}", c.name), "TypeError"));
            }
        }
        let Some(mro) = c3_order(&classes) else {
            let names: Vec<&str> = classes.iter().map(|c| c.name.as_ref()).collect();
            return Err(self.error(
                format!("Cannot create a consistent method resolution order (MRO) for bases {}", names.join(", ")),
                "TypeError",
            ));
        };
        if attrs.len() > self.max_container {
            return Err(self.container_abort("class"));
        }
        if builtin.is_some() && root.is_some() {
            return Err(self.error("multiple bases have instance lay-out conflict", "TypeError"));
        }
        let _ = builtin_at_end;
        let meta = self.derived_meta(meta, bases)?;
        let class = Rc::new(Class {
            name,
            bases: RefCell::new(classes),
            mro: RefCell::new(mro),
            exception_root: root,
            attrs: RefCell::new(attrs),
            traits: Default::default(),
            meta,
            is_type,
            builtin_base: builtin,
        });
        for v in class.attrs.borrow().values() {
            own(v, &class);
        }
        // A subclass of property, classmethod or staticmethod gets the
        // descriptor methods of the one its instances carry, unless it has its own.
        if let Some(base) = class.builtin_base.as_deref().filter(|b| super::value::descriptor_base(b)) {
            let methods: &[(&str, &str)] = match base {
                "property" => &[("__get__", HIDDEN_PROPERTY_GET), ("__set__", HIDDEN_PROPERTY_SET), ("__delete__", HIDDEN_PROPERTY_DELETE)],
                "classmethod" => &[("__get__", HIDDEN_CLASSMETHOD_GET)],
                _ => &[("__get__", HIDDEN_STATICMETHOD_GET)],
            };
            for (name, hidden_name) in methods {
                if class.lookup(name).is_none() {
                    class.attrs.borrow_mut().insert(Rc::from(*name), hidden(hidden_name));
                }
            }
        }
        self.track_class(&class);
        // Each attribute whose class has `__set_name__` hears its owner and name.
        let named: Vec<(Rc<str>, Value)> = class
            .attrs
            .borrow()
            .iter()
            .filter(|(_, v)| matches!(v, Value::Instance(i) if i.class.lookup("__set_name__").is_some()))
            .map(|(k, v)| (k.clone(), v.clone()))
            .collect();
        for (attr, v) in named {
            if let Value::Instance(i) = &v {
                if let Some(hook) = i.class.lookup("__set_name__") {
                    let bound = self.bind(hook, v.clone(), &i.class);
                    self.call_value(&bound, vec![Value::Class(class.clone()), Value::Str(attr)], Vec::new())?;
                }
            }
        }
        if class.exception_root.is_some() {
            self.exception_classes.insert(class.name.clone(), class.clone());
        }
        // The nearest base's `__init_subclass__` hears about each class made from it, as a classmethod.
        let hook = class.mro.borrow().iter().find_map(|b| b.attrs.borrow().get("__init_subclass__").cloned());
        if let Some(hook) = hook {
            let f = match &hook {
                Value::Object(o) => match o.as_ref() {
                    Object::ClassMethod(f) | Object::StaticMethod(f) => f.clone(),
                    _ => hook.clone(),
                },
                _ => hook.clone(),
            };
            self.call_value(&f, vec![Value::Class(class.clone())], kwargs)?;
        } else if !kwargs.is_empty() {
            return Err(self.error(format!("{}.__init_subclass__() takes no keyword arguments", class.name), "TypeError"));
        }
        Ok(Value::Class(class))
    }

    /// `type.__new__(meta, name, bases, attrs, **kwargs)`, and `type(name, bases, attrs)` with no meta.
    pub(crate) fn type_new(&mut self, meta: Option<Rc<Class>>, args: &[Value], kwargs: &[(Rc<str>, Value)]) -> R<Value> {
        if args.len() != 3 {
            return Err(self.error("type.__new__() takes exactly 3 arguments (name, bases, dict)", "TypeError"));
        }
        let Value::Str(class_name) = &args[0] else {
            return Err(self.error("type.__new__() argument 1 must be str", "TypeError"));
        };
        let bases = match &args[1] {
            Value::Tuple(t) => t.as_ref().clone(),
            _ => return Err(self.error("type.__new__() argument 2 must be tuple", "TypeError")),
        };
        let Value::Dict(d) = &args[2] else {
            return Err(self.error("type.__new__() argument 3 must be dict", "TypeError"));
        };
        let mut attrs = name_map(d.borrow().len());
        for (k, v) in d.borrow().iter() {
            let HKey::Str(k) = k else {
                return Err(self.error("type() attribute names must be strings", "TypeError"));
            };
            attrs.insert(k.clone(), v.clone());
        }
        // Like a class statement's, the class belongs to the module that called type().
        if !attrs.contains_key("__module__") {
            if let Some(module) = self.frame_module_name(0) {
                attrs.insert(Rc::from("__module__"), Value::str(module));
            }
        }
        self.make_class_with(class_name.clone(), &bases, attrs, meta, kwargs.to_vec())
    }

    /// [name] on [c]'s metaclass, bound to [c]: how a class answers
    /// `len(C)`, `for x in C`, `C[k]` and the like.
    pub(crate) fn meta_method(&self, c: &Rc<Class>, name: &str) -> Option<Value> {
        let m = c.meta.as_ref()?;
        let v = m.lookup(name)?;
        Some(self.bind(v, Value::Class(c.clone()), m))
    }

    /// `x: int = 1`. The value is assigned like any other; in a module or a
    /// class body the annotation is evaluated, and for a plain name goes
    /// into its scope's `__annotations__`, which is what `dataclass` reads.
    #[inline(never)]
    pub(crate) fn exec_ann_assign(&mut self, target: &Expr, annotation: &Expr, value: Option<&Expr>, env: &Rc<Env>) -> R<()> {
        if let Some(v) = value {
            let v = self.eval(v, env)?;
            self.assign(target, v, env)?;
        }
        // Only a module or a class body keeps annotations, as in Python.
        let kept = |n: &Name| matches!(n.at, NameAt::Class(_)) || (n.at == NameAt::Global && env.parent.is_none());
        if let Some(n) = match target {
            Expr::Name(n) if kept(n) => Some(&n.id),
            _ => None,
        } {
            let key: Rc<str> = Rc::from("__annotations__");
            let existing = env.vars.borrow().get(&key).cloned();
            let dict = match existing {
                Some(Value::Dict(d)) => d,
                _ => {
                    let d = Rc::new(RefCell::new(DictMap::default()));
                    env.vars.borrow_mut().insert(key, Value::Dict(d.clone()));
                    d
                }
            };
            let ann = self.annotation_value(annotation, env)?;
            dict.borrow_mut().insert(HKey::Str(n.clone()), ann);
        }
        Ok(())
    }

    /// An annotation's value: what it evaluates to, or, where that fails
    /// (a class named before it is made), its text, as under `from
    /// __future__ import annotations`. CPython raises there; plugins written
    /// before annotations were evaluated keep loading.
    pub(crate) fn annotation_value(&mut self, annotation: &Expr, env: &Rc<Env>) -> R<Value> {
        if let Expr::Str(s) = annotation {
            return Ok(Value::Str(s.clone()));
        }
        let saved = self.current_line;
        let out = match self.eval(annotation, env) {
            Ok(v) => Ok(v),
            Err(Exc::Error(e)) if !e.is_abort() => Ok(Value::str(super::unparse::unparse(annotation))),
            Err(e) => Err(e),
        };
        self.current_line = saved;
        out
    }

    /// A function's `__annotations__`: its parameters' and return's
    /// annotations, evaluated in its module the first time they are read
    /// and kept from then on (so a change to the dict stays).
    pub(crate) fn function_annotations(&mut self, f: &Rc<Function>) -> R<Value> {
        let FnBody::Def(def) = &f.body else {
            return Ok(Value::dict(Vec::<(Rc<str>, Value)>::new()));
        };
        let def = def.clone();
        let mut env = f.closure.clone();
        while let Some(p) = env.parent.clone() {
            env = p;
        }
        let mut pairs = Vec::with_capacity(def.annotations.len());
        for (name, e) in &def.annotations {
            pairs.push((name.clone(), self.annotation_value(e, &env)?));
        }
        let dict = Value::dict(pairs);
        f.set_attr(Rc::from("__annotations__"), dict.clone());
        Ok(dict)
    }

    #[inline(never)]
    pub(crate) fn exec_assert(&mut self, test: &Expr, message: Option<&Expr>, env: &Rc<Env>) -> R<()> {
        let v = self.eval(test, env)?;
        if self.truth(&v)? {
            return Ok(());
        }
        let text = match message {
            Some(m) => {
                let m = self.eval(m, env)?;
                self.to_str(&m)?
            }
            None => String::new(),
        };
        Err(self.error(text, "AssertionError"))
    }

    /// `with a as x, b:`: each manager's `__enter__` in order, the body, then
    /// each `__exit__` in reverse. An `__exit__` that returns something true
    /// swallows the error. The sandbox's own stops are never offered to it.
    #[inline(never)]
    pub(crate) fn exec_with(&mut self, items: &[(Expr, Option<Expr>)], body: &[Stmt], env: &Rc<Env>) -> R<()> {
        let Some(((manager, target), rest)) = items.split_first() else {
            return self.exec_block(body, env);
        };
        let m = self.eval(manager, env)?;
        let entered = self.call_method(&m, "__enter__", Vec::new(), Vec::new())?;
        if let Some(t) = target {
            self.assign(t, entered, env)?;
        }
        let result = self.exec_with(rest, body, env);
        match result {
            Err(Exc::Error(e)) if !e.is_abort() => {
                let value = self.caught_value(&e);
                let kind = self.type_of(&value);
                let swallow = self.call_method(&m, "__exit__", vec![kind, value.clone(), Value::None], Vec::new())?;
                if self.truth(&swallow)? {
                    Ok(())
                } else {
                    // The same object goes on: an `except` inside `__exit__`
                    // (contextlib's) took it off the raised slot.
                    self.raised = Some((Rc::from(e.kind.as_str()), e.message.clone(), value));
                    Err(Exc::Error(e))
                }
            }
            Err(Exc::Error(e)) => Err(Exc::Error(e)),
            other => {
                self.call_method(&m, "__exit__", vec![Value::None, Value::None, Value::None], Vec::new())?;
                other
            }
        }
    }

    // MARK: - tracking, so dropping the runtime frees every cycle

    fn track_class(&mut self, class: &Rc<Class>) {
        if self.classes.len() >= 64 && self.classes.len().is_power_of_two() {
            self.classes.retain(|w| w.strong_count() > 0);
        }
        self.classes.push(Rc::downgrade(class));
    }

    pub(crate) fn track_instance(&mut self, inst: &Rc<Instance>) {
        if self.instances.len() >= 64 && self.instances.len().is_power_of_two() {
            self.instances.retain(|w| w.strong_count() > 0);
        }
        self.instances.push(Rc::downgrade(inst));
    }

    // MARK: - making instances

    #[inline(never)]
    pub(crate) fn construct(&mut self, class: &Rc<Class>, args: Vec<Value>, kwargs: Vec<(Rc<str>, Value)>) -> R<Value> {
        // A metaclass's `__call__` decides what calling its classes does.
        if class.meta.is_some() {
            if let Some(call) = self.meta_method(class, "__call__") {
                return self.call_value(&call, args, kwargs);
            }
        }
        self.construct_plain(class, args, kwargs)
    }

    /// `M(name, bases, namespace)` for a metaclass M: its `__new__` (type's
    /// unless it has one) makes the class, then its `__init__` runs on it.
    fn construct_class(&mut self, meta: &Rc<Class>, args: Vec<Value>, kwargs: Vec<(Rc<str>, Value)>) -> R<Value> {
        let made = match meta.lookup("__new__") {
            Some(new) => {
                let f = match &new {
                    Value::Object(o) => match o.as_ref() {
                        Object::StaticMethod(f) | Object::ClassMethod(f) => f.clone(),
                        _ => new.clone(),
                    },
                    _ => new.clone(),
                };
                let mut all = Vec::with_capacity(args.len() + 1);
                all.push(Value::Class(meta.clone()));
                all.extend(args.iter().cloned());
                self.call_value(&f, all, kwargs.clone())?
            }
            None => self.type_new(Some(meta.clone()), &args, &kwargs)?,
        };
        if let Value::Class(c) = &made {
            if c.meta.as_ref().is_some_and(|m| m.is_subclass_of(meta)) {
                if let Some(init) = meta.lookup("__init__") {
                    let bound = self.bind(init, made.clone(), meta);
                    self.call_value(&bound, args, kwargs)?;
                }
            }
        }
        Ok(made)
    }

    /// Calling [class] as `type.__call__` does: `__new__`, then `__init__`.
    pub(crate) fn construct_plain(&mut self, class: &Rc<Class>, args: Vec<Value>, kwargs: Vec<(Rc<str>, Value)>) -> R<Value> {
        if class.is_type {
            return self.construct_class(class, args, kwargs);
        }
        // The methods still abstract: a set, or the frozenset ABCMeta keeps.
        let pending = match class.lookup("__abstractmethods__") {
            Some(Value::Set(s)) => s.borrow().iter().map(|k| k.to_value()).collect(),
            Some(v @ Value::Instance(_)) => self.iterate(&v)?,
            _ => Vec::new(),
        };
        if !pending.is_empty() {
            let mut names: Vec<String> = pending.iter().map(py_str).collect();
            names.sort();
            let quoted: Vec<String> = names.iter().map(|n| format!("'{n}'")).collect();
            return Err(self.error(
                format!(
                    "Can't instantiate abstract class {} without an implementation for abstract method{} {}",
                    class.name,
                    if names.len() == 1 { "" } else { "s" },
                    quoted.join(", ")
                ),
                "TypeError",
            ));
        }
        // `__new__`, implicitly a staticmethod taking the class. What it returns
        // is the result; `__init__` runs on it only when it is an instance of this class.
        if let Some(new) = class.lookup("__new__") {
            let f = match &new {
                Value::Object(o) => match o.as_ref() {
                    Object::StaticMethod(f) | Object::ClassMethod(f) => f.clone(),
                    _ => new.clone(),
                },
                _ => new.clone(),
            };
            let mut all = Vec::with_capacity(args.len() + 1);
            all.push(Value::Class(class.clone()));
            all.extend(args.iter().cloned());
            let made = self.call_value(&f, all, kwargs.clone())?;
            if let Value::Instance(inst) = &made {
                if inst.class.is_subclass_of(class) {
                    if let Some(init) = class.lookup("__init__") {
                        let bound = self.bind(init, made.clone(), class);
                        self.call_value(&bound, args, kwargs)?;
                    } else if let Some(p) = inst.payload().cloned() {
                        // A dict or list subclass with no __init__ of its own: the base's fills it.
                        self.builtin_init(&p, &args, &kwargs)?;
                    }
                }
            }
            return Ok(made);
        }
        let inst = Rc::new(Instance::new(class.clone()));
        self.track_instance(&inst);
        let value = Value::Instance(inst.clone());
        if let Some(base) = class.builtin_base.clone() {
            // A property (or classmethod) subclass with an `__init__` of its
            // own is given what it carries by `super().__init__(...)`, whose
            // arguments need not be the class's.
            if super::value::descriptor_base(&base) {
                if let Some(init) = class.lookup("__init__") {
                    let bound = self.bind(init, value.clone(), class);
                    self.call_value(&bound, args, kwargs)?;
                    if inst.payload().is_none() {
                        inst.set_payload(self.new_payload(&base, &[], &[])?);
                    }
                    return Ok(value);
                }
            }
            // The base's `__new__`: an empty container, or the value the
            // arguments make (`str.__new__(S, x)` is `str(x)`).
            let payload = self.new_payload(&base, &args, &kwargs)?;
            inst.set_payload(payload.clone());
            match class.lookup("__init__") {
                Some(init) => {
                    let bound = self.bind(init, value.clone(), class);
                    self.call_value(&bound, args, kwargs)?;
                }
                None => self.builtin_init(&payload, &args, &kwargs)?,
            }
            return Ok(value);
        }
        if class.exception_root.is_some() {
            inst.insert(Rc::from("args"), Value::tuple(args.clone()));
            // An ImportError's fields are None until its __init__ fills them.
            self.import_error_fields(&inst, &[], &[])?;
        }
        match class.lookup("__init__") {
            Some(init) => {
                let bound = self.bind(init, value.clone(), class);
                self.call_value(&bound, args, kwargs)?;
            }
            None => {
                self.import_error_fields(&inst, &args, &kwargs)?;
                if class.exception_root.is_none() && (!args.is_empty() || !kwargs.is_empty()) {
                    return Err(self.error(format!("{}() takes no arguments", class.name), "TypeError"));
                }
            }
        }
        Ok(value)
    }

    /// What a class attribute becomes when read through [receiver]: functions
    /// bind, a `staticmethod` unwraps, a `classmethod` binds to the class.
    pub(crate) fn bind(&self, v: Value, receiver: Value, class: &Rc<Class>) -> Value {
        match &v {
            Value::Function(_) => object(Object::Bound(receiver, v)),
            Value::Builtin(n) if n.starts_with("__") && n.ends_with("__") => object(Object::Bound(receiver, v)),
            // `get = dict.get` in a class body: a method of the built-in type, bound as one.
            Value::Builtin(n) if n.strip_prefix(super::methods::UNBOUND_PREFIX).is_some_and(|p| !super::methods::is_type_static(p)) => {
                object(Object::Bound(receiver, v))
            }
            Value::Object(o) => match o.as_ref() {
                Object::StaticMethod(f) => f.clone(),
                Object::ClassMethod(f) => object(Object::Bound(Value::Class(class.clone()), f.clone())),
                _ => v,
            },
            _ => v,
        }
    }

    /// `ImportError.__init__`'s part for a subclass instance: `msg`, and the
    /// `name` and `path` keywords. False when the class is no ImportError.
    fn import_error_fields(&mut self, inst: &Rc<Instance>, args: &[Value], kwargs: &[(Rc<str>, Value)]) -> R<bool> {
        if !inst.class.exception_root.as_deref().is_some_and(|r| super::eval::exception_matches("ImportError", r)) {
            return Ok(false);
        }
        let mut fields = [("name", Value::None), ("path", Value::None)];
        for (k, v) in kwargs {
            match fields.iter_mut().find(|(n, _)| *n == k.as_ref()) {
                Some(slot) => slot.1 = v.clone(),
                None => {
                    return Err(self.error(format!("ImportError() got an unexpected keyword argument '{k}'"), "TypeError"));
                }
            }
        }
        for (n, v) in fields {
            inst.insert(Rc::from(n), v);
        }
        inst.insert(Rc::from("msg"), if args.len() == 1 { args[0].clone() } else { Value::None });
        Ok(true)
    }

    // MARK: - attributes

    /// `inst.name`: a property, then the instance's own attributes, then the
    /// class's (bound), then `__getattr__`.
    #[inline(never)]
    pub(crate) fn instance_attr(&mut self, inst: &Rc<Instance>, name: &str) -> R<Option<Value>> {
        let traits = self.class_traits(&inst.class);
        if traits & HAS_GETATTRIBUTE != 0 {
            if let Some(hook) = inst.class.lookup("__getattribute__") {
                let bound = self.bind(hook, Value::Instance(inst.clone()), &inst.class);
                match self.call_value(&bound, vec![Value::str(name)], Vec::new()) {
                    Ok(v) => return Ok(Some(v)),
                    // As CPython: an AttributeError from it hands over to __getattr__.
                    Err(Exc::Error(e)) if !e.is_abort() && e.kind == "AttributeError" => match inst.class.lookup("__getattr__") {
                        Some(getattr) => {
                            let bound = self.bind(getattr, Value::Instance(inst.clone()), &inst.class);
                            return self.call_value(&bound, vec![Value::str(name)], Vec::new()).map(Some);
                        }
                        None => return Err(Exc::Error(e)),
                    },
                    Err(e) => return Err(e),
                }
            }
        }
        if let Some(v) = self.generic_attr(inst, name, traits)? {
            return Ok(Some(v));
        }
        if let Some(getattr) = inst.class.lookup("__getattr__") {
            let bound = self.bind(getattr, Value::Instance(inst.clone()), &inst.class);
            return self.call_value(&bound, vec![Value::str(name)], Vec::new()).map(Some);
        }
        Ok(None)
    }

    /// What `object.__getattribute__` finds: a property, the instance's own
    /// attribute, the class's (bound), and the attributes every object has.
    pub(crate) fn generic_attr(&mut self, inst: &Rc<Instance>, name: &str, traits: u8) -> R<Option<Value>> {
        // No property or descriptor anywhere in the class: the instance's
        // own attribute wins without asking the class first.
        if traits & (HAS_PROPERTY | HAS_DESCRIPTOR) == 0 {
            if let Some(v) = inst.get(name) {
                return Ok(Some(v));
            }
        }
        let from_class = inst.class.lookup(name);
        if let Some(Value::Object(o)) = &from_class {
            if let Object::Property { get, .. } = o.as_ref() {
                let get = get.clone();
                return self.call_value(&get, vec![Value::Instance(inst.clone())], Vec::new()).map(Some);
            }
        }
        // A descriptor with `__set__` or `__delete__` (a data descriptor)
        // wins over the instance's own attribute; one with only `__get__` does not.
        let getter = match &from_class {
            Some(d @ Value::Instance(di)) if traits & HAS_DESCRIPTOR != 0 => di.class.lookup("__get__").map(|g| {
                let data = di.class.lookup("__set__").is_some() || di.class.lookup("__delete__").is_some();
                (d.clone(), di.class.clone(), g, data)
            }),
            _ => None,
        };
        if let Some((d, dclass, g, true)) = &getter {
            let bound = self.bind(g.clone(), d.clone(), dclass);
            return self.call_value(&bound, vec![Value::Instance(inst.clone()), Value::Class(inst.class.clone())], Vec::new()).map(Some);
        }
        let own = inst.get(name);
        if own.is_some() {
            return Ok(own);
        }
        if let Some((d, dclass, g, _)) = getter {
            let bound = self.bind(g, d, &dclass);
            return self.call_value(&bound, vec![Value::Instance(inst.clone()), Value::Class(inst.class.clone())], Vec::new()).map(Some);
        }
        if let Some(v) = from_class {
            return Ok(Some(self.bind(v, Value::Instance(inst.clone()), &inst.class)));
        }
        match name {
            "__class__" => return Ok(Some(Value::Class(inst.class.clone()))),
            "__dict__" => return Ok(Some(Value::Dict(inst.dict()))),
            _ => {}
        }
        // What a property (or classmethod) subclass carries answers for it:
        // `fget`, `__func__`, `__doc__`. Its `setter` makes another of its class.
        if let Some(Value::Object(o)) = inst.payload() {
            if matches!(o.as_ref(), Object::Property { .. } | Object::ClassMethod(_) | Object::StaticMethod(_)) {
                if matches!(o.as_ref(), Object::Property { .. }) && matches!(name, "setter" | "getter") {
                    let remake = if name == "setter" { HIDDEN_PROPERTY_REMAKE_SETTER } else { HIDDEN_PROPERTY_REMAKE_GETTER };
                    return Ok(Some(object(Object::Bound(Value::Instance(inst.clone()), hidden(remake)))));
                }
                let carried = Value::Object(o.clone());
                if let Some(v) = self.optional_attribute(&carried, name)? {
                    return Ok(Some(v));
                }
            }
        }
        // A method of the built-in base, working on the instance's value.
        if let Some(p) = inst.payload() {
            if let Some(path) = super::methods::payload_method_path(p, name) {
                return Ok(Some(object(Object::Bound(Value::Instance(inst.clone()), Value::Builtin(Rc::from(path))))));
            }
        }
        match name {
            "__str__" => return Ok(Some(object(Object::Bound(Value::Instance(inst.clone()), hidden(HIDDEN_DEFAULT_STR))))),
            "__repr__" => return Ok(Some(object(Object::Bound(Value::Instance(inst.clone()), hidden(HIDDEN_DEFAULT_REPR))))),
            _ if pickling_dunder(name).is_some() && !inst.class.is_type => {
                return Ok(Some(object(Object::Bound(Value::Instance(inst.clone()), hidden(pickling_dunder(name).unwrap())))));
            }
            // An exception's cause and context are None until `raise … from` sets one.
            "__cause__" | "__context__" | "__traceback__" if inst.class.exception_root.is_some() => return Ok(Some(Value::None)),
            "add_note" if inst.class.exception_root.is_some() => {
                return Ok(Some(object(Object::Bound(Value::Instance(inst.clone()), hidden(HIDDEN_EXCEPTION_ADD_NOTE)))));
            }
            _ => {}
        }
        Ok(None)
    }

    /// `Cls.__dict__` and `vars(Cls)`: a read-only view of the class's own
    /// names (a copy taken now), as CPython's mappingproxy is.
    pub(crate) fn class_dict_proxy(&mut self, plain: Value) -> R<Value> {
        let proxy = self.python_builtin("mappingproxy")?;
        self.call_value(&proxy, vec![plain], Vec::new())
    }

    /// `Cls.name`.
    pub(crate) fn class_attr(&self, class: &Rc<Class>, name: &str) -> Option<Value> {
        // A class's own, never a base's.
        if name == "__qualname__" {
            return Some(Value::Str(class.qualname()));
        }
        if let Some(v) = class.lookup(name) {
            return Some(match &v {
                Value::Object(o) => match o.as_ref() {
                    Object::StaticMethod(f) => f.clone(),
                    Object::ClassMethod(f) => object(Object::Bound(Value::Class(class.clone()), f.clone())),
                    _ => v,
                },
                _ => v,
            });
        }
        if let Some(base) = &class.builtin_base {
            if super::methods::type_member(base, name) && !matches!(name, "__name__" | "__qualname__" | "__doc__") {
                // `D.fromkeys(...)` makes a D.
                if name == "fromkeys" {
                    return Some(object(Object::Bound(Value::Class(class.clone()), Value::Builtin(Rc::from(format!("{}dict.fromkeys", super::methods::UNBOUND_PREFIX))))));
                }
                return Some(Value::Builtin(Rc::from(format!("{}{base}.{name}", super::methods::UNBOUND_PREFIX))));
            }
        }
        let builtin_base = || class.builtin_base.clone().map(Value::Builtin);
        Some(match name {
            "__name__" | "__qualname__" => Value::Str(class.name.clone()),
            "__doc__" => Value::None,
            // PEP 695 type parameters, which a class written `class C[T]` would list.
            "__type_params__" => Value::tuple(Vec::new()),
            // What every class has from `object`, and a metaclass from `type`.
            "__init__" if !class.is_type => hidden(HIDDEN_BASE_INIT),
            "__new__" if !class.is_type => hidden(HIDDEN_OBJECT_NEW),
            "__init__" => hidden(HIDDEN_TYPE_INIT),
            "__new__" => hidden(HIDDEN_TYPE_NEW),
            "__setattr__" => hidden(HIDDEN_OBJECT_SETATTR),
            "__delattr__" => hidden(HIDDEN_OBJECT_DELATTR),
            "__eq__" => hidden(HIDDEN_OBJECT_EQ),
            "__ne__" => hidden(HIDDEN_OBJECT_NE),
            "__hash__" => hidden(HIDDEN_OBJECT_HASH),
            "__getattribute__" => hidden(HIDDEN_OBJECT_GETATTR),
            "__init_subclass__" => object(Object::Bound(Value::Class(class.clone()), hidden(HIDDEN_OBJECT_INIT_SUBCLASS))),
            "__subclasses__" => object(Object::Bound(Value::Class(class.clone()), hidden(HIDDEN_SUBCLASSES))),
            "__str__" => hidden(HIDDEN_DEFAULT_STR),
            "__repr__" => hidden(HIDDEN_DEFAULT_REPR),
            _ if !class.is_type && pickling_dunder(name).is_some() => hidden(pickling_dunder(name).unwrap()),
            "__base__" => class.base().map(Value::Class).or_else(builtin_base).unwrap_or(Value::Builtin(Rc::from("object"))),
            "__bases__" => {
                let mut out: Vec<Value> = class.base_list().into_iter().map(Value::Class).collect();
                // A built-in base named directly comes after the classes.
                if let Some(b) = builtin_base().filter(|_| class.bases.borrow().iter().all(|c| c.builtin_base.is_none())) {
                    out.push(b);
                }
                if out.is_empty() {
                    out.push(Value::Builtin(Rc::from("object")));
                }
                Value::tuple(out)
            }
            "__mro__" => {
                let mut out: Vec<Value> = std::iter::once(class.clone()).chain(class.mro_list()).map(Value::Class).collect();
                out.extend(builtin_base());
                // The built-in exceptions it derives from, most derived first.
                let mut kind = class.exception_root.as_deref();
                while let Some(k) = kind {
                    out.push(Value::Builtin(Rc::from(k)));
                    kind = super::eval::exception_parent(k);
                }
                out.push(Value::Builtin(Rc::from("object")));
                Value::tuple(out)
            }
            "__dict__" => {
                let pairs: Vec<(Rc<str>, Value)> = class.attrs.borrow().iter().map(|(k, v)| (k.clone(), v.clone())).collect();
                Value::dict(pairs)
            }
            _ => return None,
        })
    }

    /// `super().name`: looked up in the receiver's resolution order after
    /// the class that defined the running method, and bound to the same `self`.
    pub(crate) fn super_attr(&mut self, class: &Rc<Class>, receiver: &Value, name: &str) -> R<Option<Value>> {
        let order: Vec<Rc<Class>> = match receiver {
            Value::Instance(i) => std::iter::once(i.class.clone()).chain(i.class.mro_list()).collect(),
            Value::Class(c) => std::iter::once(c.clone()).chain(c.mro_list()).collect(),
            _ => Vec::new(),
        };
        let after: Vec<Rc<Class>> = match order.iter().position(|k| Rc::ptr_eq(k, class)) {
            Some(at) => order[at + 1..].to_vec(),
            None => class.mro_list(),
        };
        for k in after {
            if let Some(v) = k.attrs.borrow().get(name).cloned() {
                if let Value::Object(o) = &v {
                    if let Object::Property { get, .. } = o.as_ref() {
                        let get = get.clone();
                        return self.call_value(&get, vec![receiver.clone()], Vec::new()).map(Some);
                    }
                }
                // A `__new__` written in a class is implicitly static: the
                // class comes as its first argument, as with `type.__new__`.
                if name == "__new__" && matches!(v, Value::Function(_)) {
                    return Ok(Some(v));
                }
                let owner = match receiver {
                    Value::Instance(i) => i.class.clone(),
                    Value::Class(c) => c.clone(),
                    _ => k.clone(),
                };
                return Ok(Some(self.bind(v, receiver.clone(), &owner)));
            }
        }
        // Past every class: the built-in base's methods, then `type`'s for
        // a metaclass, else `object`'s.
        let base = match receiver {
            Value::Instance(i) => i.class.builtin_base.clone(),
            Value::Class(c) => c.builtin_base.clone(),
            _ => None,
        };
        if let Some(base) = base {
            if super::methods::type_member(&base, name) {
                let path = Value::Builtin(Rc::from(format!("{}{base}.{name}", super::methods::UNBOUND_PREFIX)));
                // `__new__` is static: the class comes as its first argument.
                return Ok(Some(if name == "__new__" { path } else { object(Object::Bound(receiver.clone(), path)) }));
            }
        }
        let bound = |f: &str| Some(object(Object::Bound(receiver.clone(), hidden(f))));
        let is_type = class.is_type;
        Ok(match name {
            // A static method: the class comes as the first argument.
            "__new__" => Some(hidden(if is_type { HIDDEN_TYPE_NEW } else { HIDDEN_OBJECT_NEW })),
            "__call__" if is_type => bound(HIDDEN_TYPE_CALL),
            "__init__" if is_type => bound(HIDDEN_TYPE_INIT),
            "__init_subclass__" => bound(HIDDEN_OBJECT_INIT_SUBCLASS),
            "__init__" => bound(HIDDEN_BASE_INIT),
            "__setattr__" => bound(HIDDEN_OBJECT_SETATTR),
            "__delattr__" => bound(HIDDEN_OBJECT_DELATTR),
            "__eq__" => bound(HIDDEN_OBJECT_EQ),
            "__ne__" => bound(HIDDEN_OBJECT_NE),
            "__hash__" => bound(HIDDEN_OBJECT_HASH),
            "__getattr__" | "__getattribute__" => bound(HIDDEN_OBJECT_GETATTR),
            "__str__" => bound(HIDDEN_DEFAULT_STR),
            "__repr__" => bound(HIDDEN_DEFAULT_REPR),
            _ if !is_type && pickling_dunder(name).is_some() => bound(pickling_dunder(name).unwrap()),
            _ => None,
        })
    }

    /// `obj.name = value`.
    #[inline(never)]
    pub(crate) fn set_attr(&mut self, obj: &Value, name: &Rc<str>, value: Value) -> R<()> {
        match obj {
            Value::Instance(inst) => {
                let traits = self.class_traits(&inst.class);
                if traits & (HAS_PROPERTY | HAS_SETATTR | HAS_DESCRIPTOR) == 0 {
                    return self.raw_set(inst, name.clone(), value);
                }
                // As CPython: the class's `__setattr__` first, and properties
                // and descriptors through `object.__setattr__`.
                if traits & HAS_SETATTR != 0 {
                    if let Some(setattr) = inst.class.lookup("__setattr__") {
                        let bound = self.bind(setattr, obj.clone(), &inst.class);
                        self.call_value(&bound, vec![Value::Str(name.clone()), value], Vec::new())?;
                        return Ok(());
                    }
                }
                self.object_setattr(inst, name, value)
            }
            Value::Class(c) if name.as_ref() == "__bases__" => self.set_class_bases(c, &value),
            Value::Class(c) => {
                if shapes_lookup(name, Some(&value)) || c.attrs.borrow().get(name.as_ref()).is_some_and(|old| shapes_lookup(name, Some(old))) {
                    self.class_epoch += 1;
                }
                own(&value, c);
                c.attrs.borrow_mut().insert(name.clone(), value);
                Ok(())
            }
            // Functions take attributes too: `f.calls = 0`, or what functools.wraps copies.
            Value::Function(f) => {
                if f.attr_count() >= self.max_container && !f.has_attr(name) {
                    return Err(self.container_abort("function"));
                }
                f.set_attr(name.clone(), value);
                Ok(())
            }
            // `sys.stdout = buffer` sends print's output to it until put back.
            Value::Module(m) if m.as_ref() == "sys" && matches!(name.as_ref(), "stdout" | "stderr") => {
                let target = match &value {
                    Value::Module(s) if s.as_ref() == "sys.stdout" || s.as_ref() == "sys.stderr" => None,
                    _ => Some(value),
                };
                if name.as_ref() == "stdout" {
                    self.stdout_target = target;
                } else {
                    self.stderr_target = target;
                }
                Ok(())
            }
            // What a script sets on `builtins` is what the name means everywhere.
            Value::Module(m) if m.as_ref() == "builtins" => {
                let m = m.clone();
                self.set_module_override(&m, name, Some(value));
                Ok(())
            }
            // A module written in Python takes new globals, as `mod.x = 1` gives it.
            Value::Module(m) if self.module_envs.contains_key(m.as_ref()) => {
                let env = self.module_envs[m.as_ref()].clone();
                env.vars.borrow_mut().insert(name.clone(), value);
                Ok(())
            }
            // Any other module keeps what is set on it beside its own members:
            // `json.dumps = fake` for a test, put back afterwards.
            Value::Module(m) => {
                let m = m.clone();
                self.set_module_override(&m, name, Some(value));
                Ok(())
            }
            // A built-in exception takes attributes as CPython's do: `err.extra = …`.
            Value::Exception(e) => {
                // `e.args = [...]` keeps a tuple, as CPython's does.
                let value = if name.as_ref() == "args" { Value::tuple(self.iterate(&value)?) } else { value };
                if let Value::Dict(d) = self.exception_store(e, name) {
                    if d.borrow().len() >= self.max_container && d.borrow().get(&StrKey(name)).is_none() {
                        return Err(self.container_abort("dict"));
                    }
                    d.borrow_mut().insert(HKey::Str(name.clone()), value);
                }
                Ok(())
            }
            other => Err(self.error(
                format!("cannot set attribute '{name}' on '{}'; only class instances take new attributes", other.type_name()),
                "AttributeError",
            )),
        }
    }

    /// `object.__setattr__`: a property's setter or a data descriptor's
    /// `__set__` when the class has one by that name, else the instance's own.
    pub(crate) fn object_setattr(&mut self, inst: &Rc<Instance>, name: &Rc<str>, value: Value) -> R<()> {
        match inst.class.lookup(name) {
            Some(ref d @ Value::Instance(ref di)) => {
                if let Some(set) = di.class.lookup("__set__") {
                    let bound = self.bind(set, d.clone(), &di.class);
                    self.call_value(&bound, vec![Value::Instance(inst.clone()), value], Vec::new())?;
                    return Ok(());
                }
                if di.class.lookup("__delete__").is_some() {
                    return Err(self.error(format!("__set__ is not defined for the descriptor '{name}'"), "AttributeError"));
                }
            }
            Some(Value::Object(o)) => {
                if let Object::Property { set, .. } = o.as_ref() {
                    if set.is_none() {
                        return Err(self.error(
                            format!("property '{name}' of '{}' object has no setter", inst.class.name),
                            "AttributeError",
                        ));
                    }
                    let set = set.clone();
                    self.call_value(&set, vec![Value::Instance(inst.clone()), value], Vec::new())?;
                    return Ok(());
                }
            }
            _ => {}
        }
        self.raw_set(inst, name.clone(), value)
    }

    /// `object.__delattr__`: a data descriptor's `__delete__`, a property's
    /// deleter, or the instance's own attribute.
    pub(crate) fn object_delattr(&mut self, inst: &Rc<Instance>, name: &str) -> R<()> {
        match inst.class.lookup(name) {
            Some(ref d @ Value::Instance(ref di)) => {
                if let Some(del) = di.class.lookup("__delete__") {
                    let bound = self.bind(del, d.clone(), &di.class);
                    self.call_value(&bound, vec![Value::Instance(inst.clone())], Vec::new())?;
                    return Ok(());
                }
            }
            Some(Value::Object(o)) if matches!(o.as_ref(), Object::Property { .. }) => {
                return Err(self.error(format!("property '{name}' of '{}' object has no deleter", inst.class.name), "AttributeError"));
            }
            _ => {}
        }
        if inst.remove(name) {
            Ok(())
        } else {
            Err(self.error(format!("'{}' object has no attribute '{name}'", inst.class.name), "AttributeError"))
        }
    }

    pub(crate) fn raw_set(&mut self, inst: &Rc<Instance>, name: Rc<str>, value: Value) -> R<()> {
        if inst.len() >= self.max_container && !inst.has(&name) {
            return Err(self.container_abort("object"));
        }
        inst.insert(name, value);
        Ok(())
    }

    /// `del obj.name`.
    pub(crate) fn del_attr(&mut self, obj: &Value, name: &str) -> R<()> {
        let removed = match obj {
            Value::Instance(inst) => {
                if let Some(delattr) = inst.class.lookup("__delattr__") {
                    let bound = self.bind(delattr, obj.clone(), &inst.class);
                    self.call_value(&bound, vec![Value::str(name)], Vec::new())?;
                    return Ok(());
                }
                let inst = inst.clone();
                return self.object_delattr(&inst, name);
            }
            Value::Class(c) => {
                let old = c.attrs.borrow_mut().shift_remove(name);
                if old.as_ref().is_some_and(|v| shapes_lookup(name, Some(v))) {
                    self.class_epoch += 1;
                }
                old.is_some()
            }
            Value::Function(f) => f.del_attr(name),
            Value::Exception(e) => match self.exception_store(e, name) {
                Value::Dict(d) => d.borrow_mut().shift_remove(&StrKey(name)).is_some(),
                _ => false,
            },
            Value::Module(m) if m.as_ref() == "builtins" => {
                let m = m.clone();
                self.set_module_override(&m, &Rc::from(name), None)
            }
            Value::Module(m) if self.module_envs.contains_key(m.as_ref()) => {
                self.module_envs[m.as_ref()].vars.borrow_mut().shift_remove(name).is_some()
            }
            Value::Module(m) => {
                let m = m.clone();
                self.set_module_override(&m, &Rc::from(name), None)
            }
            _ => false,
        };
        if removed {
            Ok(())
        } else {
            Err(self.error(format!("'{}' object has no attribute '{name}'", obj.type_name()), "AttributeError"))
        }
    }

    // MARK: - operator methods

    /// Call [name] on [v] when it is an instance whose class defines it.
    pub(crate) fn dunder(&mut self, v: &Value, name: &str, args: Vec<Value>) -> R<Option<Value>> {
        if let Value::Instance(inst) = v {
            if let Some(m) = inst.class.lookup(name) {
                let bound = self.special_bound(m, v, &inst.class)?;
                return self.call_value(&bound, args, Vec::new()).map(Some);
            }
            // The built-in base's, on the instance's value.
            if inst.payload().is_some() {
                let inst = inst.clone();
                return self.payload_dunder(&inst, name, args, Vec::new());
            }
        }
        Ok(None)
    }

    /// What an instance's `__index__` gives, as `operator.index` reads it;
    /// None for anything that is not an instance or has none.
    pub(crate) fn index_of_instance(&mut self, v: &Value) -> R<Option<i64>> {
        match self.index_value_of_instance(v)? {
            Some(Value::Int(i)) => Ok(Some(i)),
            Some(_) => Err(self.error(format!("cannot fit '{}' into an index-sized integer", v.type_name()), "IndexError")),
            None => Ok(None),
        }
    }

    /// [index_of_instance] for an int of any size.
    pub(crate) fn index_value_of_instance(&mut self, v: &Value) -> R<Option<Value>> {
        if !matches!(v, Value::Instance(_)) {
            return Ok(None);
        }
        match self.dunder(v, "__index__", Vec::new())? {
            Some(r @ (Value::Int(_) | Value::Big(_))) => Ok(Some(r)),
            Some(Value::Bool(b)) => Ok(Some(Value::Int(b as i64))),
            Some(other) => Err(self.error(format!("__index__ returned non-int (type {})", other.type_name()), "TypeError")),
            None => Ok(None),
        }
    }

    /// The builtins that ask an instance argument for a number: `int(x)`
    /// its `__int__`, `abs(x)` its `__abs__`, `hex(x)` its `__index__`, and
    /// so on. None when the builtin runs as usual.
    pub(crate) fn number_protocol(&mut self, name: &str, args: &[Value], kwargs: &[(Rc<str>, Value)]) -> R<Option<Value>> {
        let Some(first) = args.first() else { return Ok(None) };
        let is_inst = |v: &Value| matches!(v, Value::Instance(_));
        let not_int = |me: &Self, v: &Value| me.error(format!("'{}' object cannot be interpreted as an integer", v.type_name()), "TypeError");
        match name {
            "int" if args.len() == 1 && kwargs.is_empty() && is_inst(first) => {
                for hook in ["__int__", "__index__", "__trunc__"] {
                    if let Some(r) = self.dunder(first, hook, Vec::new())? {
                        return match r {
                            Value::Int(_) | Value::Big(_) => Ok(Some(r)),
                            Value::Bool(b) => Ok(Some(Value::Int(b as i64))),
                            other => Err(self.error(format!("{hook} returned non-int (type {})", other.type_name()), "TypeError")),
                        };
                    }
                }
                Err(self.error(
                    format!("int() argument must be a string, a bytes-like object or a real number, not '{}'", first.type_name()),
                    "TypeError",
                ))
            }
            "float" if args.len() == 1 && is_inst(first) => {
                if let Some(r) = self.dunder(first, "__float__", Vec::new())? {
                    return match r {
                        Value::Float(_) => Ok(Some(r)),
                        other => Err(self.error(
                            format!("{}.__float__ returned non-float (type {})", first.type_name(), other.type_name()),
                            "TypeError",
                        )),
                    };
                }
                if let Some(i) = self.index_value_of_instance(first)? {
                    return self.call_builtin("float", &[i], &[]).map(Some);
                }
                Err(self.error(format!("float() argument must be a string or a real number, not '{}'", first.type_name()), "TypeError"))
            }
            "bool" if args.len() == 1 => Ok(Some(Value::Bool(self.truth(first)?))),
            "bytes" if args.len() == 1 && is_inst(first) => {
                if let Some(r) = self.dunder(first, "__bytes__", Vec::new())? {
                    return match r {
                        Value::Bytes(_) => Ok(Some(r)),
                        other => Err(self.error(format!("__bytes__ returned non-bytes (type {})", other.type_name()), "TypeError")),
                    };
                }
                if let Some(i) = self.index_of_instance(first)? {
                    return self.call_builtin("bytes", &[Value::Int(i)], kwargs).map(Some);
                }
                let items = self.iterate(first)?;
                self.call_builtin("bytes", &[Value::list(items)], kwargs).map(Some)
            }
            "abs" if is_inst(first) => match self.dunder(first, "__abs__", Vec::new())? {
                Some(r) => Ok(Some(r)),
                None => Err(self.error(format!("bad operand type for abs(): '{}'", first.type_name()), "TypeError")),
            },
            "round" if is_inst(first) => match self.dunder(first, "__round__", args[1..].to_vec())? {
                Some(r) => Ok(Some(r)),
                None => Err(self.error(format!("type {} doesn't define __round__ method", first.type_name()), "TypeError")),
            },
            "hex" | "oct" | "bin" | "chr" if args.len() == 1 && is_inst(first) => match self.index_value_of_instance(first)? {
                Some(i) => self.call_builtin(name, &[i], kwargs).map(Some),
                None => Err(not_int(self, first)),
            },
            "divmod" if args.len() == 2 => {
                if let Some(r) = self.dunder(&args[0], "__divmod__", vec![args[1].clone()])? {
                    if !is_not_implemented(&r) {
                        return Ok(Some(r));
                    }
                }
                if let Some(r) = self.dunder(&args[1], "__rdivmod__", vec![args[0].clone()])? {
                    if !is_not_implemented(&r) {
                        return Ok(Some(r));
                    }
                }
                Err(self.error(
                    format!("unsupported operand type(s) for divmod(): '{}' and '{}'", args[0].type_name(), args[1].type_name()),
                    "TypeError",
                ))
            }
            "pow" if args.len() == 3 && is_inst(first) => match self.dunder(first, "__pow__", args[1..].to_vec())? {
                Some(r) if !is_not_implemented(&r) => Ok(Some(r)),
                _ => Err(self.error(
                    format!("unsupported operand type(s) for ** or pow(): '{}', '{}', '{}'", args[0].type_name(), args[1].type_name(), args[2].type_name()),
                    "TypeError",
                )),
            },
            "range" => {
                let mut ints = Vec::with_capacity(args.len());
                for a in args {
                    if is_inst(a) {
                        match self.index_value_of_instance(a)? {
                            Some(i) => ints.push(i),
                            None => return Err(not_int(self, a)),
                        }
                    } else {
                        ints.push(a.clone());
                    }
                }
                self.call_builtin("range", &ints, kwargs).map(Some)
            }
            _ => Ok(None),
        }
    }

    /// What a special method found on the class is called as: a function
    /// bound to the receiver, or whatever a descriptor's `__get__` hands
    /// back (`unittest.mock` keeps its magic methods behind one).
    pub(crate) fn special_bound(&mut self, m: Value, receiver: &Value, class: &Rc<Class>) -> R<Value> {
        if let Value::Instance(di) = &m {
            if let Some(g) = di.class.lookup("__get__") {
                let getter = self.bind(g, m.clone(), &di.class);
                return self.call_value(&getter, vec![receiver.clone(), Value::Class(class.clone())], Vec::new());
            }
        }
        Ok(self.bind(m, receiver.clone(), class))
    }

    /// `a op b` when either side is an instance.
    pub(crate) fn instance_binary(&mut self, op: BinOp, a: &Value, b: &Value) -> R<Value> {
        let (forward, reflected) = operator_methods(op);
        if let Some(v) = self.dunder(a, forward, vec![b.clone()])? {
            if !is_not_implemented(&v) {
                return Ok(v);
            }
        }
        if let Some(v) = self.dunder(b, reflected, vec![a.clone()])? {
            if !is_not_implemented(&v) {
                return Ok(v);
            }
        }
        // A built-in operator takes a subclass of its type as the value it
        // is: `"x" + S("y")` is str's own `+`, though str has no `__radd__`.
        if payload_of(a).is_some() || payload_of(b).is_some() {
            let (x, y) = (plain_value(a.clone()), plain_value(b.clone()));
            if !matches!(x, Value::Instance(_)) && !matches!(y, Value::Instance(_)) {
                return self.binary_op(op, &x, &y);
            }
        }
        // `"%s has host bits set" % obj`: str's own formatting.
        if let (BinOp::Mod, Value::Str(s)) = (op, a) {
            return Ok(Value::str(self.printf_style(s, b)?));
        }
        if let (BinOp::Mod, Value::Bytes(f)) = (op, a) {
            return Ok(Value::bytes(&self.bytes_printf(f, b)?));
        }
        // `"ab" * n` repeats by what `n.__index__()` says.
        if op == BinOp::Mul {
            let is_seq = |v: &Value| matches!(v, Value::Str(_) | Value::List(_) | Value::Tuple(_) | Value::Bytes(_));
            if is_seq(a) {
                if let Some(n) = self.index_of_instance(b)? {
                    return self.binary_op(op, a, &Value::Int(n));
                }
            } else if is_seq(b) {
                if let Some(n) = self.index_of_instance(a)? {
                    return self.binary_op(op, &Value::Int(n), b);
                }
            }
        }
        let symbol = if op == BinOp::Pow { "** or pow()" } else { super::eval::op_symbol(op) };
        Err(self.error(format!("unsupported operand type(s) for {symbol}: '{}' and '{}'", a.type_name(), b.type_name()), "TypeError"))
    }

    /// Python truth, asking `__bool__` and then `__len__` of an instance.
    pub(crate) fn truth(&mut self, v: &Value) -> R<bool> {
        if let Value::Instance(_) = v {
            if let Some(r) = self.dunder(v, "__bool__", Vec::new())? {
                return Ok(r.truthy());
            }
            if let Some(r) = self.dunder(v, "__len__", Vec::new())? {
                return Ok(r.as_int().unwrap_or(0) != 0);
            }
            return Ok(true);
        }
        Ok(v.truthy())
    }

    /// `==`, asking `__eq__` when either side is an instance, or holds one:
    /// `[ANY] == [5]` asks `ANY`.
    pub(crate) fn eq(&mut self, a: &Value, b: &Value) -> R<bool> {
        match (a, b) {
            (Value::Instance(_), _) | (_, Value::Instance(_)) => {
                for (x, y) in [(a, b), (b, a)] {
                    if let Some(r) = self.dunder(x, "__eq__", vec![y.clone()])? {
                        if !is_not_implemented(&r) {
                            return self.truth(&r);
                        }
                    }
                }
                Ok(py_identical(a, b))
            }
            (Value::Class(_), _) | (_, Value::Class(_)) if meta_eq_class(a) || meta_eq_class(b) => {
                for (x, y) in [(a, b), (b, a)] {
                    if let Value::Class(c) = x {
                        if let Some(h) = self.meta_method(c, "__eq__") {
                            let r = self.call_value(&h, vec![y.clone()], Vec::new())?;
                            if !is_not_implemented(&r) {
                                return self.truth(&r);
                            }
                        }
                    }
                }
                Ok(py_identical(a, b))
            }
            (Value::List(x), Value::List(y)) if !Rc::ptr_eq(x, y) && (holds_instance(a) || holds_instance(b)) => {
                let (x, y) = (x.borrow().clone(), y.borrow().clone());
                self.eq_items(&x, &y)
            }
            (Value::Tuple(x), Value::Tuple(y)) if holds_instance(a) || holds_instance(b) => self.eq_items(x, y),
            (Value::Dict(x), Value::Dict(y)) if !Rc::ptr_eq(x, y) && (holds_instance(a) || holds_instance(b)) => {
                let (x, y) = (x.borrow().clone(), y.borrow().clone());
                if x.len() != y.len() {
                    return Ok(false);
                }
                self.eq_enter()?;
                let mut same = true;
                for (k, v) in x.iter() {
                    let r = match y.get(k) {
                        Some(w) => self.eq(v, w),
                        None => Ok(false),
                    };
                    match r {
                        Ok(true) => {}
                        other => {
                            same = false;
                            if let Err(e) = other {
                                self.eq_depth -= 1;
                                return Err(e);
                            }
                            break;
                        }
                    }
                }
                self.eq_depth -= 1;
                Ok(same)
            }
            _ => Ok(py_equals(a, b)),
        }
    }

    fn eq_enter(&mut self) -> R<()> {
        if self.eq_depth >= 200 {
            return Err(self.error("maximum recursion depth exceeded in comparison", "RecursionError"));
        }
        self.eq_depth += 1;
        Ok(())
    }

    /// Two sequences item by item, the same object counting as equal
    /// without asking it, as Python's lists and tuples do.
    fn eq_items(&mut self, x: &[Value], y: &[Value]) -> R<bool> {
        if x.len() != y.len() {
            return Ok(false);
        }
        self.eq_enter()?;
        let mut result = Ok(true);
        for (p, q) in x.iter().zip(y) {
            if let (Value::Instance(i), Value::Instance(j)) = (p, q) {
                if Rc::ptr_eq(i, j) {
                    continue;
                }
            }
            match self.eq(p, q) {
                Ok(true) => {}
                other => {
                    result = other;
                    break;
                }
            }
        }
        self.eq_depth -= 1;
        result
    }

    /// Where `needle` first is in `items` from `from` on, by `==`.
    pub(crate) fn position_eq(&mut self, items: &[Value], needle: &Value, from: usize) -> R<Option<usize>> {
        if !holds_instance(needle) && !items.iter().any(holds_instance) {
            return Ok(items.iter().skip(from).position(|v| py_equals(v, needle)).map(|i| i + from));
        }
        for (i, v) in items.iter().enumerate().skip(from) {
            if let (Value::Instance(p), Value::Instance(q)) = (v, needle) {
                if Rc::ptr_eq(p, q) {
                    return Ok(Some(i));
                }
            }
            if self.eq(v, needle)? {
                return Ok(Some(i));
            }
        }
        Ok(None)
    }

    /// How many of `items` equal `needle`.
    pub(crate) fn count_eq(&mut self, items: &[Value], needle: &Value) -> R<usize> {
        let mut n = 0;
        let mut from = 0;
        while let Some(i) = self.position_eq(items, needle, from)? {
            n += 1;
            from = i + 1;
        }
        Ok(n)
    }

    /// `<`, `<=`, `>`, `>=` when either side is an instance, with Python's reflection.
    pub(crate) fn instance_compare(&mut self, op: CmpOp, a: &Value, b: &Value) -> R<bool> {
        let (forward, reflected) = match op {
            CmpOp::Lt => ("__lt__", "__gt__"),
            CmpOp::Le => ("__le__", "__ge__"),
            CmpOp::Gt => ("__gt__", "__lt__"),
            _ => ("__ge__", "__le__"),
        };
        if let Some(r) = self.dunder(a, forward, vec![b.clone()])? {
            if !is_not_implemented(&r) {
                return self.truth(&r);
            }
        }
        if let Some(r) = self.dunder(b, reflected, vec![a.clone()])? {
            if !is_not_implemented(&r) {
                return self.truth(&r);
            }
        }
        let symbol = match op {
            CmpOp::Lt => "<",
            CmpOp::Le => "<=",
            CmpOp::Gt => ">",
            _ => ">=",
        };
        Err(self.error(format!("'{symbol}' not supported between instances of '{}' and '{}'", a.type_name(), b.type_name()), "TypeError"))
    }

    /// `Cls[key]`: the class's `__class_getitem__`, implicitly a classmethod.
    pub(crate) fn class_getitem(&mut self, c: &Rc<Class>, key: &Value) -> R<Value> {
        if let Some(f) = self.meta_method(c, "__getitem__") {
            return self.call_value(&f, vec![key.clone()], Vec::new());
        }
        let Some(hook) = c.lookup("__class_getitem__") else {
            // `D[str, int]` for a dict subclass: an alias, as the built-in base's.
            if c.builtin_base.is_some() {
                let alias = self.python_builtin("GenericAlias")?;
                return self.call_value(&alias, vec![Value::Class(c.clone()), key.clone()], Vec::new());
            }
            return Err(self.error(format!("type '{}' is not subscriptable", c.name), "TypeError"));
        };
        let f = match &hook {
            Value::Object(o) => match o.as_ref() {
                Object::ClassMethod(f) | Object::StaticMethod(f) => f.clone(),
                _ => hook.clone(),
            },
            _ => hook.clone(),
        };
        self.call_value(&f, vec![Value::Class(c.clone()), key.clone()], Vec::new())
    }

    /// `for member in SomeEnum`: a class that keeps its members in
    /// `_member_map_` (what the `enum` module does) iterates over them.
    pub(crate) fn iterate_class(&mut self, c: &Rc<Class>) -> R<Vec<Value>> {
        if let Some(f) = self.meta_method(c, "__iter__") {
            let it = self.call_value(&f, Vec::new(), Vec::new())?;
            return self.iterate(&it);
        }
        match c.lookup("_member_map_") {
            Some(Value::Dict(d)) => Ok(d.borrow().values().cloned().collect()),
            _ => Err(self.error(format!("type object '{}' is not iterable", c.name), "TypeError")),
        }
    }

    /// Every item `for x in inst` would see, held to the container cap.
    pub(crate) fn iterate_instance(&mut self, v: &Value) -> R<Vec<Value>> {
        let mut it = self.instance_iter(v)?;
        self.collect_iter(&mut it, "iterator")
    }

    /// The (key, value) pairs of a dict, or of an object with `keys()` and
    /// `__getitem__`: what `**mapping` and `dict(mapping)` read.
    pub(crate) fn mapping_pairs(&mut self, v: &Value) -> R<Vec<(HKey, Value)>> {
        match v {
            Value::Dict(d) => Ok(d.borrow().iter().map(|(k, v)| (k.clone(), v.clone())).collect()),
            // A dict subclass that iterates as a dict does is read as one, as
            // CPython does: its own keys() and __getitem__ are not asked.
            Value::Instance(i) if matches!(i.payload(), Some(Value::Dict(_))) && !i.class.defines("__iter__") => {
                let Some(Value::Dict(d)) = i.payload() else { unreachable!() };
                Ok(d.borrow().iter().map(|(k, v)| (k.clone(), v.clone())).collect())
            }
            Value::Instance(_) => {
                let keys = self.call_method(v, "keys", Vec::new(), Vec::new())?;
                let mut out = Vec::new();
                for k in self.iterate(&keys)? {
                    let item = self.dunder(v, "__getitem__", vec![k.clone()])?.unwrap_or(Value::None);
                    out.push((self.hashable(&k)?, item));
                }
                Ok(out)
            }
            other => Err(self.error(format!("'{}' object is not a mapping", other.type_name()), "TypeError")),
        }
    }

    // MARK: - str and repr

    /// `str(v)`, asking `__str__` (then `__repr__`) of instances.
    pub(crate) fn to_str(&mut self, v: &Value) -> R<String> {
        match v {
            Value::Instance(inst) => {
                for name in ["__str__", "__repr__"] {
                    // A str subclass is its own text unless it says otherwise.
                    if name == "__repr__" {
                        if let Some(Value::Str(s)) = inst.payload() {
                            return Ok(s.to_string());
                        }
                    }
                    if let Some(m) = inst.class.lookup(name) {
                        let bound = self.special_bound(m, v, &inst.class)?;
                        return match self.call_value(&bound, Vec::new(), Vec::new())? {
                            Value::Str(s) => Ok(s.to_string()),
                            other => Err(self.error(format!("{name} returned non-string (type {})", other.type_name()), "TypeError")),
                        };
                    }
                }
                if let Some(p) = inst.payload().cloned() {
                    return self.to_str(&p);
                }
                Ok(py_str(v))
            }
            Value::List(_) | Value::Tuple(_) | Value::Dict(_) | Value::Set(_) => self.to_repr(v),
            Value::Object(o) if matches!(o.as_ref(), Object::DictView(..)) => self.to_repr(v),
            // `e.args = (...)` set later: str(e) is what the new args give.
            Value::Exception(e) if self.exception_attr(e, "args").is_some() => {
                let args = self.exception_attr(e, "args").unwrap_or(Value::None);
                let items = if let Value::Tuple(t) = &args { t.as_ref().clone() } else { vec![args] };
                match items.len() {
                    0 => Ok(String::new()),
                    1 if e.kind == "KeyError" => self.to_repr(&items[0]),
                    1 => self.to_str(&items[0]),
                    _ => self.to_repr(&Value::tuple(items)),
                }
            }
            Value::Big(b) => super::bigint::to_decimal(b).map_err(|(m, k)| self.error(m, k)),
            Value::Class(c) if c.meta.is_some() => {
                for name in ["__str__", "__repr__"] {
                    if let Some(m) = self.meta_method(c, name) {
                        return match self.call_value(&m, Vec::new(), Vec::new())? {
                            Value::Str(s) => Ok(s.to_string()),
                            other => Err(self.error(format!("{name} returned non-string (type {})", other.type_name()), "TypeError")),
                        };
                    }
                }
                Ok(py_str(v))
            }
            _ => Ok(py_str(v)),
        }
    }

    /// `repr(v)`, asking `__repr__` of instances, down through containers.
    pub(crate) fn to_repr(&mut self, v: &Value) -> R<String> {
        self.repr_depth += 1;
        let r = if self.repr_depth >= REPR_NESTING { Ok(None) } else { self.repr_inner(v).map(Some) };
        self.repr_depth -= 1;
        Ok(match r? {
            Some(s) => s,
            None => match v {
                Value::List(_) => "[...]".into(),
                Value::Tuple(_) => "(...)".into(),
                Value::Dict(_) => "{...}".into(),
                other => py_repr(other),
            },
        })
    }

    fn repr_inner(&mut self, v: &Value) -> R<String> {
        Ok(match v {
            Value::Big(b) => super::bigint::to_decimal(b).map_err(|(m, k)| self.error(m, k))?,
            Value::Object(o) if matches!(o.as_ref(), Object::DictView(..)) => {
                let Object::DictView(k, d) = o.as_ref() else { unreachable!() };
                format!("{}({})", k.type_name(), self.to_repr(&Value::list(view_items(*k, d)))?)
            }
            Value::Class(c) if c.meta.is_some() => match self.meta_method(c, "__repr__") {
                Some(m) => match self.call_value(&m, Vec::new(), Vec::new())? {
                    Value::Str(s) => s.to_string(),
                    other => return Err(self.error(format!("__repr__ returned non-string (type {})", other.type_name()), "TypeError")),
                },
                None => py_repr(v),
            },
            Value::Instance(inst) => match inst.class.lookup("__repr__") {
                Some(m) => {
                    let bound = self.special_bound(m, v, &inst.class)?;
                    match self.call_value(&bound, Vec::new(), Vec::new())? {
                        Value::Str(s) => s.to_string(),
                        other => return Err(self.error(format!("__repr__ returned non-string (type {})", other.type_name()), "TypeError")),
                    }
                }
                None => match inst.payload().cloned() {
                    Some(p) => self.to_repr(&p)?,
                    None => py_repr(v),
                },
            },
            Value::List(l) => {
                let items = l.borrow().clone();
                let mut parts = Vec::with_capacity(items.len());
                for i in &items {
                    parts.push(self.to_repr(i)?);
                }
                format!("[{}]", parts.join(", "))
            }
            Value::Tuple(t) => {
                let mut parts = Vec::with_capacity(t.len());
                for i in t.iter() {
                    parts.push(self.to_repr(i)?);
                }
                if parts.len() == 1 {
                    format!("({},)", parts[0])
                } else {
                    format!("({})", parts.join(", "))
                }
            }
            Value::Dict(d) => {
                let pairs: Vec<(HKey, Value)> = d.borrow().iter().map(|(k, v)| (k.clone(), v.clone())).collect();
                let mut parts = Vec::with_capacity(pairs.len());
                for (k, v) in &pairs {
                    parts.push(format!("{}: {}", self.to_repr(&k.to_value())?, self.to_repr(v)?));
                }
                format!("{{{}}}", parts.join(", "))
            }
            Value::Set(s) => {
                let items: Vec<Value> = s.borrow().iter().map(HKey::to_value).collect();
                if items.is_empty() {
                    "set()".into()
                } else {
                    let mut parts = Vec::with_capacity(items.len());
                    for i in &items {
                        parts.push(self.to_repr(i)?);
                    }
                    format!("{{{}}}", parts.join(", "))
                }
            }
            other => py_repr(other),
        })
    }

    // MARK: - exceptions as classes

    /// Whether `except [clause]` catches an error of [kind], counting the
    /// script's own exception classes and their bases.
    /// Which of [handlers] catches an exception of [kind]: a bare `except:`,
    /// a plain name by name, any other type expression by its value, which
    /// is worked out only now.
    pub(crate) fn handler_for(&mut self, handlers: &[ExceptHandler], kind: &str, env: &Rc<Env>) -> R<Option<usize>> {
        for (i, h) in handlers.iter().enumerate() {
            if (h.types.is_empty() && h.exprs.is_empty()) || h.types.iter().any(|t| self.exception_is(t, kind)) {
                return Ok(Some(i));
            }
            for (e, lenient) in &h.exprs {
                let v = match self.eval(e, env) {
                    Ok(v) => v,
                    Err(Exc::Error(err)) if *lenient && !err.is_abort() => continue,
                    Err(other) => return Err(other),
                };
                match self.catches(&v, kind) {
                    Ok(true) => return Ok(Some(i)),
                    Ok(false) => {}
                    Err(_) if *lenient => {}
                    Err(other) => return Err(other),
                }
            }
        }
        Ok(None)
    }

    /// Whether the value of an `except` type expression catches [kind]: a
    /// class, a built-in exception, or a tuple of them.
    fn catches(&mut self, v: &Value, kind: &str) -> R<bool> {
        match v {
            Value::Tuple(items) => {
                for x in items.iter() {
                    if self.catches(x, kind)? {
                        return Ok(true);
                    }
                }
                Ok(false)
            }
            Value::Class(c) => Ok(self.exception_is(&c.name, kind)),
            Value::Builtin(n) if EXCEPTION_KINDS.contains(&n.as_ref()) => Ok(self.exception_is(n, kind)),
            _ => Err(self.error("catching classes that do not inherit from BaseException is not allowed", "TypeError")),
        }
    }

    pub(crate) fn exception_is(&self, clause: &str, kind: &str) -> bool {
        // A class answers by its own bases: a BaseExceptionGroup is no Exception.
        if let Some(c) = self.exception_classes.get(kind) {
            if c.lineage().iter().any(|n| n.as_ref() == clause) {
                return true;
            }
            return c.exception_root.as_ref().is_some_and(|root| exception_matches(clause, root));
        }
        exception_matches(clause, kind)
    }

    /// `raise inst`: remember the instance so `except … as e` hands back the
    /// same object, and unwind with its class name and message.
    pub(crate) fn raise_instance(&mut self, inst: &Rc<Instance>) -> Exc {
        if inst.class.exception_root.is_none() {
            return self.error("exceptions must derive from Exception", "TypeError");
        }
        let value = Value::Instance(inst.clone());
        let message = match self.to_str(&value) {
            Ok(m) => m,
            Err(e) => return e,
        };
        self.raised = Some((inst.class.name.clone(), message.clone(), value));
        self.error(message, &inst.class.name)
    }

    /// What `except … as e` binds for [error]: the instance that was raised,
    /// when it was one, or a built-in exception value.
    pub(crate) fn caught_value(&mut self, error: &PyError) -> Value {
        if let Some((kind, message, value)) = &self.raised {
            if kind.as_ref() == error.kind && *message == error.message {
                return value.clone();
            }
        }
        if let Some(class) = self.exception_classes.get(error.kind.as_str()).cloned() {
            // Raised by name from the host (a PermissionError, an HTTPError):
            // make it an instance of the class the script can match on.
            let inst = Rc::new(Instance::new(class));
            inst.insert(Rc::from("args"), Value::tuple(vec![Value::str(&error.message)]));
            if super::eval::exception_matches("ImportError", &error.kind) {
                inst.insert(Rc::from("name"), super::eval::import_error_name(&error.message));
                inst.insert(Rc::from("path"), Value::None);
                inst.insert(Rc::from("msg"), Value::str(&error.message));
            }
            self.track_instance(&inst);
            return Value::Instance(inst);
        }
        Value::Exception(Rc::new(ExceptionValue::new(error.kind.clone(), error.message.clone())))
    }

    // MARK: - modules written in Python

    /// Whether [name] names a module a script could import.
    pub(crate) fn module_exists(&self, name: &str) -> bool {
        self.enabled_modules.contains(&name)
            || self.host_modules.contains_key(name)
            || self.source_modules.contains_key(name)
            || self.module_envs.contains_key(name)
            || self.is_package_prefix(name)
    }

    pub(crate) fn is_package_prefix(&self, name: &str) -> bool {
        let prefix = format!("{name}.");
        self.source_modules.keys().any(|k| k.starts_with(&prefix)) || self.host_modules.keys().any(|k| k.starts_with(&prefix))
    }

    /// `.x` and `..x` resolved against the module doing the importing.
    /// The package a module's relative imports start from: its
    /// `__package__`, else worked out from its `__name__`, as importlib does.
    pub(crate) fn package_of(&self, package: Option<&Value>, name: Option<&Value>) -> Option<String> {
        if let Some(Value::Str(p)) = package {
            return Some(p.to_string());
        }
        match name {
            Some(Value::Str(n)) if n.as_ref() == "__main__" => Some(String::new()),
            Some(Value::Str(n)) if self.packages.contains(n.as_ref()) => Some(n.to_string()),
            Some(Value::Str(n)) => Some(n.rsplit_once('.').map(|(p, _)| p.to_string()).unwrap_or_default()),
            _ => None,
        }
    }

    /// The package of the module [env] belongs to: where an import in a
    /// function resolves, whichever module happens to be running it.
    pub(crate) fn package_of_env(&self, env: &Env) -> Option<String> {
        let vars = env.module().vars.borrow();
        self.package_of(vars.get("__package__"), vars.get("__name__"))
    }

    /// [name] with its leading dots resolved against [package] (the
    /// importing module's), or against the module loading now when unknown.
    pub(crate) fn resolve_module(&self, name: &str, package: Option<String>) -> R<Rc<str>> {
        if !name.starts_with('.') {
            return Ok(Rc::from(name));
        }
        let dots = name.chars().take_while(|c| *c == '.').count();
        let rest = &name[dots..];
        let package = package.or_else(|| {
            let current = self.current_module.as_ref();
            self.package_of(None, Some(&Value::str(current)))
        });
        let package = package.unwrap_or_default();
        let mut package: Vec<&str> = if package.is_empty() { Vec::new() } else { package.split('.').collect() };
        for _ in 1..dots {
            if package.pop().is_none() {
                return Err(self.error("attempted relative import beyond the top", "ImportError"));
            }
        }
        if !rest.is_empty() {
            package.push(rest);
        }
        if package.is_empty() {
            return Err(self.error("a relative import needs a module name here", "ImportError"));
        }
        Ok(Rc::from(package.join(".")))
    }

    /// Load [name] and each package above it, running Python sources once.
    /// An object a script put in `sys.modules` is the module; a name nothing
    /// else knows goes to the finders in `sys.meta_path`.
    pub(crate) fn ensure_module(&mut self, name: &str) -> R<()> {
        let parts: Vec<&str> = name.split('.').collect();
        for i in 1..=parts.len() {
            let prefix = parts[..i].join(".");
            if self.object_modules.contains_key(&prefix) {
                continue;
            }
            match self.sys_modules_entry(&prefix) {
                Some(Value::None) => {
                    return Err(self.error(format!("import of {prefix} halted; None in sys.modules"), "ModuleNotFoundError"));
                }
                Some(Value::Module(m)) if m.as_ref() == prefix => {}
                Some(other) => {
                    self.object_modules.insert(prefix, other);
                    continue;
                }
                None => {}
            }
            if !self.module_exists(&prefix) {
                if self.import_from_meta_path(&prefix)? {
                    continue;
                }
                return Err(self.error(
                    format!("no module named '{prefix}' (available: {})", self.importable_modules().join(", ")),
                    // CPython's kind, an ImportError: `except ModuleNotFoundError` catches it.
                    "ModuleNotFoundError",
                ));
            }
            if self.module_envs.contains_key(&prefix) {
                continue;
            }
            if let Some(source) = self.source_modules.get(&prefix).map(|s| s.text()) {
                self.load_source(&prefix, &source)?;
            } else if !self.host_modules.contains_key(&prefix) && !self.enabled_modules.contains(&prefix.as_str()) {
                // A folder of modules with no __init__.py: an empty namespace.
                let env = Env::new(None);
                env.define(&Rc::from("__name__"), Value::str(&prefix));
                self.packages.insert(prefix.clone());
                self.define_spec(&prefix, &env)?;
                self.module_envs.insert(prefix.clone(), env);
            }
            self.note_loaded(&prefix);
        }
        Ok(())
    }

    fn load_source(&mut self, name: &str, source: &str) -> R<()> {
        let program = parse(source).map_err(|e| {
            let message = format!("in module '{name}': {}", e.message);
            let mut e = PyError::at(message, &e.kind, e.line);
            e.file = self.module_files.get(name).cloned();
            e
        })?;
        let env = Env::new(None);
        env.define(&Rc::from("__name__"), Value::str(name));
        self.define_spec(name, &env)?;
        // Registered before it runs, so a cycle sees the half-made module rather than looping.
        self.module_envs.insert(name.to_string(), env.clone());
        self.closures.push(Rc::downgrade(&env));
        let saved_module = std::mem::replace(&mut self.current_module, Rc::from(name));
        let saved_line = self.current_line;
        self.module_runs.push((self.frames.len(), Rc::from(name)));
        let mut r = self.exec_block(&program, &env);
        self.module_runs.pop();
        if let Err(Exc::Error(e)) = &mut r {
            self.note_frame(e, "<module>", name, saved_line);
        }
        self.current_module = saved_module;
        self.current_line = saved_line;
        if let Err(e) = r {
            self.module_envs.remove(name);
            return Err(e);
        }
        Ok(())
    }

    /// A module as an import binds it: the object a loader made, or the module itself.
    pub(crate) fn module_value(&self, name: &str) -> Value {
        self.object_modules.get(name).cloned().unwrap_or_else(|| Value::Module(Rc::from(name)))
    }

    /// What `sys.modules` holds for [name], once a script has read `sys.modules`.
    fn sys_modules_entry(&self, name: &str) -> Option<Value> {
        let values = self.sys_values.borrow();
        let Some(Value::Dict(d)) = values.get("modules") else { return None };
        let found = d.borrow().get(&super::value::StrKey(name)).cloned();
        found
    }

    /// Put [name] in `sys.modules`, if a script has it, as importing does.
    fn note_loaded(&mut self, name: &str) {
        let d = self.sys_values.borrow().get("modules").cloned();
        if let Some(Value::Dict(d)) = d {
            let present = d.borrow().get(&super::value::StrKey(name)).is_some();
            if !present {
                let value = self.module_value(name);
                d.borrow_mut().insert(HKey::Str(Rc::from(name)), value);
            }
        }
    }

    /// Import [name] through `sys.meta_path`, as importlib's _find_spec and
    /// _load do: the first finder whose `find_spec` gives a spec wins, its
    /// loader's `create_module` makes the module (or a fresh one is made),
    /// and `exec_module` fills it. False when no finder knows the name.
    pub(crate) fn import_from_meta_path(&mut self, name: &str) -> R<bool> {
        let finders = match self.sys_values.borrow().get("meta_path") {
            Some(Value::List(l)) => l.borrow().clone(),
            _ => return Ok(false),
        };
        if finders.is_empty() {
            return Ok(false);
        }
        let saved = self.current_line;
        let path = match name.rsplit_once('.') {
            Some((parent, _)) => {
                let module = self.module_value(parent);
                self.optional_attribute(&module, "__path__")?.unwrap_or(Value::None)
            }
            None => Value::None,
        };
        for finder in finders {
            let Some(find_spec) = self.optional_attribute(&finder, "find_spec")? else { continue };
            let spec = self.call_value(&find_spec, vec![Value::str(name), path.clone(), Value::None], Vec::new())?;
            if matches!(spec, Value::None) {
                continue;
            }
            let loader = self.optional_attribute(&spec, "loader")?.unwrap_or(Value::None);
            if matches!(loader, Value::None) {
                return Err(self.error(format!("no module named '{name}': its spec has no loader"), "ImportError"));
            }
            let mut module = match self.optional_attribute(&loader, "create_module")? {
                Some(create) => self.call_value(&create, vec![spec.clone()], Vec::new())?,
                None => Value::None,
            };
            if matches!(module, Value::None) {
                let env = Env::new(None);
                env.define(&Rc::from("__name__"), Value::str(name));
                env.define(&Rc::from("__spec__"), spec.clone());
                env.define(&Rc::from("__loader__"), loader.clone());
                let parent = self.optional_attribute(&spec, "parent")?.unwrap_or(Value::None);
                env.define(&Rc::from("__package__"), parent);
                self.module_envs.insert(name.to_string(), env);
                module = Value::Module(Rc::from(name));
            } else if !matches!(&module, Value::Module(m) if m.as_ref() == name) {
                if self.optional_attribute(&module, "__spec__")?.is_none_or(|s| matches!(s, Value::None)) {
                    // As _init_module_attrs: a module that will not take it keeps going without.
                    let _ = self.set_attr(&module, &Rc::from("__spec__"), spec.clone());
                }
                self.object_modules.insert(name.to_string(), module.clone());
            }
            let sys_modules = self.sys_member("modules");
            if let Some(Value::Dict(d)) = &sys_modules {
                d.borrow_mut().insert(HKey::Str(Rc::from(name)), module.clone());
            }
            if let Some(exec) = self.optional_attribute(&loader, "exec_module")? {
                self.call_value(&exec, vec![module.clone()], Vec::new())?;
            } else if let Some(load) = self.optional_attribute(&loader, "load_module")? {
                let loaded = self.call_value(&load, vec![Value::str(name)], Vec::new())?;
                if !matches!(&loaded, Value::Module(m) if m.as_ref() == name) {
                    self.object_modules.insert(name.to_string(), loaded);
                }
            }
            // The module may have put something else in its place, as CPython allows.
            match self.sys_modules_entry(name) {
                Some(Value::Module(m)) if m.as_ref() == name => {}
                Some(Value::None) | None => {}
                Some(other) => {
                    self.object_modules.insert(name.to_string(), other);
                }
            }
            if let Some((parent, child)) = name.rsplit_once('.') {
                let parent = self.module_value(parent);
                let value = self.module_value(name);
                let _ = self.set_attr(&parent, &Rc::from(child), value);
            }
            self.current_line = saved;
            return Ok(true);
        }
        self.current_line = saved;
        Ok(false)
    }

    /// `getattr(v, name, None)`, as an Option: errors other than AttributeError pass through.
    pub(crate) fn optional_attribute(&mut self, v: &Value, name: &str) -> R<Option<Value>> {
        match self.attribute(v, name) {
            Ok(x) => Ok(Some(x)),
            Err(Exc::Error(e)) if !e.is_abort() && e.kind == "AttributeError" => Ok(None),
            Err(e) => Err(e),
        }
    }

    /// `__spec__`, `__package__` and `__loader__` of a module about to run,
    /// as importlib sets them: a ModuleSpec naming it, its parent package,
    /// and the file it came from where the host named one.
    pub(crate) fn define_spec(&mut self, name: &str, env: &Rc<Env>) -> R<()> {
        // The module ModuleSpec itself is written in gets none, nor does _builtins.
        if matches!(name, "_builtins" | "_builtins_spec") {
            return Ok(());
        }
        let package = self.packages.contains(name);
        let parent = if package { name } else { name.rsplit_once('.').map(|(p, _)| p).unwrap_or("") };
        // As CPython's, the spec's origin is the module's `__file__`.
        let file = self.module_file_path(name, package);
        let origin = file.as_deref().map(Value::str).unwrap_or(Value::None);
        let saved = self.current_line;
        let class = self.python_builtin("ModuleSpec")?;
        let kwargs = vec![(Rc::from("origin"), origin.clone()), (Rc::from("is_package"), Value::Bool(package))];
        let spec = self.call_value(&class, vec![Value::str(name), Value::None], kwargs)?;
        if !matches!(origin, Value::None) {
            self.set_attr(&spec, &Rc::from("has_location"), Value::Bool(true))?;
        }
        self.current_line = saved;
        env.define(&Rc::from("__spec__"), spec);
        env.define(&Rc::from("__package__"), Value::str(parent));
        env.define(&Rc::from("__loader__"), Value::None);
        // Where the module's file would be: under /plugin/ for the plugin's
        // own, /lib/python3.13/ for the standard library. Packages work out
        // paths from it at load time; reading them still raises PermissionError.
        if let Some(path) = &file {
            env.define(&Rc::from("__file__"), Value::str(path));
        }
        if package {
            let dir = file.as_deref().and_then(|f| f.rsplit_once('/')).map(|(d, _)| Value::str(d));
            env.define(&Rc::from("__path__"), Value::list(dir.into_iter().collect()));
        }
        Ok(())
    }

    /// The `__file__` of module [name]: its plugin file under /plugin/, or
    /// for a module written in Python that the interpreter brings, where
    /// CPython's would be. None for a native module.
    pub(crate) fn module_file_path(&self, name: &str, package: bool) -> Option<String> {
        if let Some(file) = self.module_files.get(name) {
            return Some(format!("{PLUGIN_ROOT}/{}", file.trim_start_matches("./")));
        }
        if !self.source_modules.contains_key(name) {
            return None;
        }
        let path = name.replace('.', "/");
        Some(if package { format!("{LIBRARY_ROOT}/{path}/__init__.py") } else { format!("{LIBRARY_ROOT}/{path}.py") })
    }

    /// A member of a module written in Python, or a submodule already loaded.
    pub(crate) fn source_member(&self, module: &str, name: &str) -> Option<Value> {
        if let Some(env) = self.module_envs.get(module) {
            if let Some(v) = env.vars.borrow().get(name) {
                return Some(v.clone());
            }
            if let Some(v) = self.globals_dict_get(env, name) {
                return Some(v);
            }
        }
        let sub = format!("{module}.{name}");
        if self.module_envs.contains_key(&sub) || self.host_modules.contains_key(&sub) {
            return Some(Value::Module(Rc::from(sub)));
        }
        None
    }

    // MARK: - built-ins that classes brought

    /// The built-ins added with classes. None when [name] is not one of them.
    #[inline(never)]
    pub(crate) fn class_builtin(&mut self, name: &str, args: &[Value], kwargs: &[(Rc<str>, Value)]) -> R<Option<Value>> {
        let arg = |i: usize| args.get(i).cloned();
        Ok(Some(match name {
            "getattr" => {
                if args.len() < 2 || args.len() > 3 {
                    return Err(self.error("getattr() takes 2 or 3 arguments", "TypeError"));
                }
                let attr = self.attr_name(&args[1], "getattr")?;
                match self.attribute(&args[0], &attr) {
                    Ok(v) => v,
                    Err(Exc::Error(e)) if args.len() == 3 && !e.is_abort() && e.kind == "AttributeError" => args[2].clone(),
                    Err(e) => return Err(e),
                }
            }
            "hasattr" => {
                self.arity(name, args, 2)?;
                let attr = self.attr_name(&args[1], "hasattr")?;
                match self.attribute(&args[0], &attr) {
                    Ok(_) => Value::Bool(true),
                    Err(Exc::Error(e)) if !e.is_abort() && e.kind == "AttributeError" => Value::Bool(false),
                    Err(e) => return Err(e),
                }
            }
            "setattr" => {
                self.arity(name, args, 3)?;
                let attr = self.attr_name(&args[1], "setattr")?;
                self.set_attr(&args[0], &Rc::from(attr.as_str()), args[2].clone())?;
                Value::None
            }
            "delattr" => {
                self.arity(name, args, 2)?;
                let attr = self.attr_name(&args[1], "delattr")?;
                self.del_attr(&args[0], &attr)?;
                Value::None
            }
            "vars" => {
                self.arity(name, args, 1)?;
                match &args[0] {
                    Value::Instance(i) => Value::Dict(i.dict()),
                    Value::Class(_) | Value::Module(_) => self.attribute(&args[0], "__dict__")?,
                    Value::Builtin(b) if b.as_ref() == "object" || super::builtins::is_type_name(b) => self.attribute(&args[0], "__dict__")?,
                    other => return Err(self.error(format!("vars() argument must have __dict__, not '{}'", other.type_name()), "TypeError")),
                }
            }
            "iter" if args.len() == 2 => {
                // `iter(callable, sentinel)`: calls until the sentinel comes back.
                let helper = self.python_builtin("__iter_call__")?;
                self.call_value(&helper, args.to_vec(), Vec::new())?
            }
            "iter" => {
                self.arity(name, args, 1)?;
                match &args[0] {
                    Value::Instance(_) => match self.dunder(&args[0], "__iter__", Vec::new())? {
                        Some(it @ Value::Instance(_)) => it,
                        Some(Value::Object(o)) if matches!(o.as_ref(), Object::Iterator(_) | Object::Generator(_)) => Value::Object(o),
                        Some(other) => {
                            let it = self.iter_of(&other)?;
                            iterator_object("iterator", it)
                        }
                        None => {
                            let it = self.instance_iter(&args[0])?;
                            iterator_object("iterator", it)
                        }
                    },
                    Value::Object(o) if matches!(o.as_ref(), Object::Iterator(_) | Object::Generator(_)) => args[0].clone(),
                    other => {
                        let kind = match other {
                            Value::List(_) => "list_iterator",
                            Value::Tuple(_) => "tuple_iterator",
                            Value::Str(_) => "str_ascii_iterator",
                            Value::Dict(_) => "dict_keyiterator",
                            Value::Set(_) => "set_iterator",
                            Value::Object(o) if matches!(o.as_ref(), Object::Range(..)) => "range_iterator",
                            Value::Object(o) if matches!(o.as_ref(), Object::BigRange(_)) => "longrange_iterator",
                            _ => "iterator",
                        };
                        let it = self.iter_of(other)?;
                        iterator_object(kind, it)
                    }
                }
            }
            "next" => {
                if args.is_empty() || args.len() > 2 {
                    return Err(self.error("next() takes 1 or 2 arguments", "TypeError"));
                }
                let item = match &args[0] {
                    Value::Object(o) => match o.as_ref() {
                        Object::Generator(_) => match self.generator_method(o, "__next__", &[]) {
                            Ok(v) => Some(v),
                            Err(Exc::Error(e)) if !e.is_abort() && e.kind == "StopIteration" && args.len() == 2 => None,
                            Err(e) => return Err(e),
                        },
                        Object::Iterator(_) => {
                            let o = o.clone();
                            self.object_next(&o)?
                        }
                        _ => return Err(self.error(format!("'{}' object is not an iterator", args[0].type_name()), "TypeError")),
                    },
                    Value::Instance(_) => match self.dunder(&args[0], "__next__", Vec::new()) {
                        Ok(Some(v)) => Some(v),
                        Ok(None) => return Err(self.error(format!("'{}' object is not an iterator", args[0].type_name()), "TypeError")),
                        Err(Exc::Error(e)) if !e.is_abort() && e.kind == "StopIteration" && args.len() == 2 => None,
                        Err(e) => return Err(e),
                    },
                    other => return Err(self.error(format!("'{}' object is not an iterator", other.type_name()), "TypeError")),
                };
                match item {
                    Some(v) => v,
                    None => match arg(1) {
                        Some(d) => d,
                        None => return Err(self.error("", "StopIteration")),
                    },
                }
            }
            "property" => {
                let get = arg(0).or_else(|| kwarg(kwargs, "fget")).unwrap_or(Value::None);
                let set = arg(1).or_else(|| kwarg(kwargs, "fset")).unwrap_or(Value::None);
                object(Object::Property { get, set })
            }
            "staticmethod" => {
                self.arity(name, args, 1)?;
                object(Object::StaticMethod(args[0].clone()))
            }
            "classmethod" => {
                self.arity(name, args, 1)?;
                object(Object::ClassMethod(args[0].clone()))
            }
            "super" => self.make_super(args)?,
            "object" => {
                self.arity(name, args, 0)?;
                let class = self.object_class();
                self.construct(&class, Vec::new(), Vec::new())?
            }
            "issubclass" => {
                self.arity(name, args, 2)?;
                Value::Bool(self.subclass_check(&args[0], &args[1])?)
            }
            "id" => {
                self.arity(name, args, 1)?;
                // A value held behind a pointer is that pointer, so two live
                // tuples or strings never share an id; a number is its value.
                let at = identity(&args[0]);
                Value::Int(match HKey::from_value(&args[0]) {
                    _ if at != 0 => at,
                    Some(HKey::Ref(_)) | None => at,
                    Some(k) => {
                        use std::hash::{Hash, Hasher};
                        let mut h = std::collections::hash_map::DefaultHasher::new();
                        k.hash(&mut h);
                        (h.finish() >> 1) as i64
                    }
                })
            }
            "hash" => {
                self.arity(name, args, 1)?;
                Value::Int(self.hash_of(&args[0])?)
            }
            HIDDEN_BASE_INIT => {
                if let Some(Value::Instance(inst)) = args.first() {
                    if inst.class.exception_root.is_some() {
                        inst.insert(Rc::from("args"), Value::tuple(args[1..].to_vec()));
                        let inst = inst.clone();
                        if self.import_error_fields(&inst, &args[1..], kwargs)? {
                            return Ok(Some(Value::None));
                        }
                    } else if let Some(base) = inst.class.builtin_base.clone().filter(|b| super::value::descriptor_base(b) && inst.payload().is_none()) {
                        // `super().__init__(fget, ...)` in a property subclass: what it carries.
                        let carried = self.new_payload(&base, &args[1..], kwargs)?;
                        inst.set_payload(carried);
                        return Ok(Some(Value::None));
                    } else if let Some(p) = inst.payload().cloned() {
                        self.builtin_init(&p, &args[1..], kwargs)?;
                        return Ok(Some(Value::None));
                    }
                }
                if !kwargs.is_empty() {
                    return Err(self.error("object.__init__() takes exactly one argument (the instance to initialize)", "TypeError"));
                }
                Value::None
            }
            HIDDEN_OBJECT_SETATTR => {
                let (Some(Value::Instance(inst)), Some(attr), Some(value)) = (arg(0), arg(1), arg(2)) else {
                    return Err(self.error("__setattr__ needs an object, a name and a value", "TypeError"));
                };
                let attr = self.attr_name(&attr, "__setattr__")?;
                self.object_setattr(&inst, &Rc::from(attr.as_str()), value)?;
                Value::None
            }
            HIDDEN_OBJECT_DELATTR => {
                let (Some(Value::Instance(inst)), Some(attr)) = (arg(0), arg(1)) else {
                    return Err(self.error("__delattr__ needs an object and a name", "TypeError"));
                };
                let attr = self.attr_name(&attr, "__delattr__")?;
                self.object_delattr(&inst, &attr)?;
                Value::None
            }
            HIDDEN_OBJECT_GETATTR => {
                let (Some(Value::Instance(inst)), Some(attr)) = (arg(0), arg(1)) else {
                    return Err(self.error("__getattribute__ needs an object and a name", "TypeError"));
                };
                let attr = self.attr_name(&attr, "__getattribute__")?;
                let traits = self.class_traits(&inst.class);
                match self.generic_attr(&inst, &attr, traits)? {
                    Some(v) => v,
                    None => return Err(self.error(format!("'{}' object has no attribute '{attr}'", inst.class.name), "AttributeError")),
                }
            }
            HIDDEN_TYPE_NEW => {
                let meta = match arg(0) {
                    Some(Value::Class(m)) if m.is_type => Some(m),
                    Some(Value::Builtin(n)) if n.as_ref() == "type" => None,
                    _ => return Err(self.error("type.__new__(X): X is not a type object", "TypeError")),
                };
                return self.type_new(meta, &args[1..], kwargs).map(Some);
            }
            HIDDEN_TYPE_CALL => {
                let Some(Value::Class(c)) = arg(0) else {
                    return Err(self.error("type.__call__(X): X is not a class", "TypeError"));
                };
                return self.construct_plain(&c, args[1..].to_vec(), kwargs.to_vec()).map(Some);
            }
            HIDDEN_TYPE_INIT => Value::None,
            HIDDEN_PROPERTY_GET | HIDDEN_PROPERTY_SET | HIDDEN_PROPERTY_DELETE | HIDDEN_CLASSMETHOD_GET | HIDDEN_STATICMETHOD_GET => {
                let Some(Value::Instance(d)) = arg(0) else {
                    return Err(self.error("descriptor needs its instance", "TypeError"));
                };
                let Some(Value::Object(carried)) = d.payload().cloned() else {
                    return Err(self.error(format!("'{}' object was not initialized", d.class.name), "TypeError"));
                };
                let obj = arg(1).unwrap_or(Value::None);
                match (name, carried.as_ref()) {
                    (HIDDEN_PROPERTY_GET, Object::Property { get, .. }) => {
                        if obj.is_none() {
                            Value::Instance(d.clone())
                        } else if get.is_none() {
                            return Err(self.error(format!("property {}of '{}' object has no getter", descriptor_name(&d, &obj), obj.type_name()), "AttributeError"));
                        } else {
                            let get = get.clone();
                            return self.call_value(&get, vec![obj], Vec::new()).map(Some);
                        }
                    }
                    (HIDDEN_PROPERTY_SET, Object::Property { set, .. }) => {
                        if set.is_none() {
                            return Err(self.error(format!("property {}of '{}' object has no setter", descriptor_name(&d, &obj), obj.type_name()), "AttributeError"));
                        }
                        let set = set.clone();
                        self.call_value(&set, vec![obj, arg(2).unwrap_or(Value::None)], Vec::new())?;
                        Value::None
                    }
                    (HIDDEN_PROPERTY_DELETE, Object::Property { .. }) => {
                        return Err(self.error(format!("property {}of '{}' object has no deleter", descriptor_name(&d, &obj), obj.type_name()), "AttributeError"));
                    }
                    (HIDDEN_CLASSMETHOD_GET, Object::ClassMethod(f)) => {
                        let owner = match arg(2) {
                            Some(t) if !t.is_none() => t,
                            _ => self.type_of(&obj),
                        };
                        object(Object::Bound(owner, f.clone()))
                    }
                    (HIDDEN_STATICMETHOD_GET, Object::StaticMethod(f)) => f.clone(),
                    _ => return Err(self.error("descriptor carries the wrong kind of value", "TypeError")),
                }
            }
            HIDDEN_PROPERTY_REMAKE_SETTER | HIDDEN_PROPERTY_REMAKE_GETTER => {
                let (Some(Value::Instance(d)), Some(f)) = (arg(0), arg(1)) else {
                    return Err(self.error("setter() takes exactly one argument", "TypeError"));
                };
                let Some(Value::Object(carried)) = d.payload().cloned() else {
                    return Err(self.error(format!("'{}' object was not initialized", d.class.name), "TypeError"));
                };
                let Object::Property { get, set } = carried.as_ref() else {
                    return Err(self.error("setter() of a non-property", "TypeError"));
                };
                let pair = if name == HIDDEN_PROPERTY_REMAKE_SETTER { vec![get.clone(), f] } else { vec![f, set.clone()] };
                let class = d.class.clone();
                return self.construct(&class, pair, Vec::new()).map(Some);
            }
            HIDDEN_SUBCLASSES => {
                let of = arg(0).unwrap_or(Value::None);
                let found: Vec<Value> = self
                    .classes
                    .iter()
                    .filter_map(std::rc::Weak::upgrade)
                    .filter(|c| match &of {
                        Value::Class(base) => c.bases.borrow().iter().any(|b| Rc::ptr_eq(b, base)),
                        // A built-in type's: classes deriving from it straight, not through another class.
                        Value::Builtin(name) if name.as_ref() == "object" => c.bases.borrow().is_empty() && c.builtin_base.is_none(),
                        Value::Builtin(name) => {
                            c.builtin_base.as_deref() == Some(name.as_ref()) && !c.bases.borrow().iter().any(|b| b.builtin_base.as_deref() == Some(name.as_ref()))
                        }
                        _ => false,
                    })
                    .map(Value::Class)
                    .collect();
                Value::list(found)
            }
            HIDDEN_FUNCTION_GET => match (arg(0), arg(1)) {
                (Some(f), None | Some(Value::None)) => f,
                (Some(f), Some(obj)) => object(Object::Bound(obj, f)),
                _ => return Err(self.error("__get__(None, None) is invalid", "TypeError")),
            },
            HIDDEN_OBJECT_INIT_SUBCLASS => {
                if !kwargs.is_empty() {
                    let who = match arg(0) {
                        Some(Value::Class(c)) => c.name.to_string(),
                        _ => "object".to_string(),
                    };
                    return Err(self.error(format!("{who}.__init_subclass__() takes no keyword arguments"), "TypeError"));
                }
                Value::None
            }
            HIDDEN_OBJECT_NEW => {
                // `object.__new__(cls)`: an instance with no attributes and no __init__ run.
                let Some(Value::Class(c)) = arg(0) else {
                    return Err(self.error("object.__new__(X): X is not a class", "TypeError"));
                };
                return self.new_instance_of(&c, &args[1..], kwargs).map(Some);
            }
            // As CPython, object.__str__ shows what the class's __repr__ gives.
            HIDDEN_DEFAULT_STR => match arg(0) {
                Some(Value::Instance(i)) if matches!(i.payload(), Some(Value::Str(_))) => i.payload().cloned().unwrap(),
                Some(v @ Value::Instance(_)) => Value::str(self.to_repr(&v)?),
                other => Value::str(py_str(&other.unwrap_or(Value::None))),
            },
            HIDDEN_OBJECT_EQ => {
                let (Some(a), Some(b)) = (arg(0), arg(1)) else {
                    return Err(self.error("__eq__ expected 1 argument", "TypeError"));
                };
                if py_identical(&a, &b) {
                    Value::Bool(true)
                } else {
                    Value::Builtin(Rc::from("NotImplemented"))
                }
            }
            HIDDEN_OBJECT_NE => {
                let (Some(a), Some(b)) = (arg(0), arg(1)) else {
                    return Err(self.error("__ne__ expected 1 argument", "TypeError"));
                };
                // The inverse of what `__eq__` says, unless it has no answer.
                let eq = match self.dunder(&a, "__eq__", vec![b.clone()])? {
                    Some(r) => r,
                    None if py_identical(&a, &b) => Value::Bool(true),
                    None => Value::Builtin(Rc::from("NotImplemented")),
                };
                if is_not_implemented(&eq) {
                    eq
                } else {
                    Value::Bool(!self.truth(&eq)?)
                }
            }
            HIDDEN_OBJECT_REDUCE_EX | HIDDEN_OBJECT_REDUCE | HIDDEN_OBJECT_GETSTATE | HIDDEN_EXCEPTION_ADD_NOTE => {
                let f = self.python_builtin(name)?;
                self.call_value(&f, args.to_vec(), kwargs.to_vec())?
            }
            HIDDEN_OBJECT_HASH => match arg(0) {
                Some(v) => Value::Int(identity(&v) >> 4),
                None => return Err(self.error("__hash__ expected an object", "TypeError")),
            },
            HIDDEN_DEFAULT_REPR => Value::str(py_repr(&arg(0).unwrap_or(Value::None))),
            HIDDEN_PROPERTY_SETTER | HIDDEN_PROPERTY_GETTER => {
                let (Some(Value::Object(p)), Some(f)) = (arg(0), arg(1)) else {
                    return Err(self.error("setter() needs a function", "TypeError"));
                };
                let Object::Property { get, set } = p.as_ref() else {
                    return Err(self.error("setter() belongs to a property", "TypeError"));
                };
                if name == HIDDEN_PROPERTY_SETTER {
                    object(Object::Property { get: get.clone(), set: f })
                } else {
                    object(Object::Property { get: f, set: set.clone() })
                }
            }
            _ => return Ok(None),
        }))
    }

    fn attr_name(&self, v: &Value, func: &str) -> R<String> {
        match v {
            Value::Str(s) => Ok(s.to_string()),
            other => Err(self.error(format!("{func}(): attribute name must be string, not '{}'", other.type_name()), "TypeError")),
        }
    }

    /// `super()` inside a method, or `super(Class, obj)`.
    fn make_super(&mut self, args: &[Value]) -> R<Value> {
        if args.len() == 2 {
            let Value::Class(c) = &args[0] else {
                return Err(self.error("super() argument 1 must be a class", "TypeError"));
            };
            return Ok(object(Object::Super { class: c.clone(), receiver: args[1].clone() }));
        }
        if !args.is_empty() {
            return Err(self.error("super() takes no arguments, or a class and an object", "TypeError"));
        }
        let Some((f, env)) = self.frames.last().cloned() else {
            return Err(self.error("super(): no arguments outside a method", "RuntimeError"));
        };
        let owner = f.owner.borrow().as_ref().and_then(|w| w.upgrade());
        let Some(class) = owner else {
            return Err(self.error("super() works only inside a method defined in a class body", "RuntimeError"));
        };
        // The method's first parameter, which is its first slot.
        let receiver = if f.signature().positional.is_empty() { None } else { env.slots.borrow().first().cloned().flatten() };
        let Some(receiver) = receiver else {
            return Err(self.error("super(): the method has no 'self' argument", "RuntimeError"));
        };
        Ok(object(Object::Super { class, receiver }))
    }

    fn object_class(&mut self) -> Rc<Class> {
        if let Some(c) = &self.plain_object {
            return c.clone();
        }
        let c = Rc::new(Class {
            name: Rc::from("object"),
            bases: RefCell::new(Vec::new()),
            mro: RefCell::new(Vec::new()),
            exception_root: None,
            attrs: RefCell::new(name_map(0)),
            traits: Default::default(),
            meta: None,
            is_type: false,
            builtin_base: None,
        });
        self.plain_object = Some(c.clone());
        c
    }

    /// `isinstance(v, ty)` and `except`-style matching, for classes and the built-in types.
    pub(crate) fn is_instance(&self, value: &Value, ty: &Value) -> bool {
        match ty {
            Value::Tuple(t) => t.iter().any(|x| self.is_instance(value, x)),
            Value::Class(c) => match value {
                Value::Instance(i) => i.class.is_subclass_of(c),
                Value::Class(k) => k.meta.as_ref().is_some_and(|m| m.is_subclass_of(c)),
                _ => false,
            },
            Value::Builtin(name) if matches!(value, Value::Instance(i) if i.class.builtin_base.as_deref() == Some(name.as_ref())) => true,
            Value::Builtin(name) => match name.as_ref() {
                "str" => matches!(value, Value::Str(_)),
                "int" => matches!(value, Value::Int(_) | Value::Bool(_) | Value::Big(_)),
                "float" => matches!(value, Value::Float(_)),
                "complex" => matches!(value, Value::Complex(..)),
                "bool" => matches!(value, Value::Bool(_)),
                "list" => matches!(value, Value::List(_)),
                "tuple" => matches!(value, Value::Tuple(_)),
                "dict" => matches!(value, Value::Dict(_)),
                "set" => matches!(value, Value::Set(_)),
                "bytes" => matches!(value, Value::Bytes(_)),
                "slice" => matches!(value, Value::Object(o) if matches!(o.as_ref(), Object::Slice(..))),
                "range" => matches!(value, Value::Object(o) if matches!(o.as_ref(), Object::Range(..) | Object::BigRange(_))),
                "type" => matches!(value, Value::Class(_)) || matches!(value, Value::Builtin(n) if super::builtins::is_type_name(n)),
                "object" => true,
                kind if EXCEPTION_KINDS.contains(&kind) => match value {
                    Value::Exception(e) => self.exception_is(kind, &e.kind),
                    Value::Instance(i) => i.class.exception_root.is_some() && self.exception_is(kind, &i.class.name),
                    _ => false,
                },
                // The other built-in types: function, generator, module and the like.
                other if super::builtins::is_type_name(other) => {
                    matches!(self.type_of(value), Value::Builtin(t) if t.as_ref() == other)
                }
                _ => false,
            },
            _ => false,
        }
    }

    /// `issubclass(sub, ty)`, for classes and the built-in types, asking a
    /// metaclass's `__subclasscheck__` when the plain answer is no.
    pub(crate) fn subclass_check(&mut self, sub: &Value, ty: &Value) -> R<bool> {
        if let Value::Tuple(t) = ty {
            for x in t.iter() {
                if self.subclass_check(sub, x)? {
                    return Ok(true);
                }
            }
            return Ok(false);
        }
        let plain = match sub {
            Value::Class(c) => match ty {
                Value::Builtin(n) if n.as_ref() == "type" => c.is_type,
                _ => self.class_matches(c, ty),
            },
            Value::Builtin(n) if super::builtins::is_type_name(n) => match ty {
                Value::Builtin(m) => {
                    n == m
                        || m.as_ref() == "object"
                        || (n.as_ref() == "bool" && m.as_ref() == "int")
                        || (EXCEPTION_KINDS.contains(&n.as_ref()) && EXCEPTION_KINDS.contains(&m.as_ref()) && self.exception_is(m, n))
                }
                _ => false,
            },
            _ => return Err(self.error("issubclass() arg 1 must be a class", "TypeError")),
        };
        if plain {
            return Ok(true);
        }
        if let Value::Class(c) = ty {
            if let Some(hook) = self.meta_method(c, "__subclasscheck__") {
                let r = self.call_value(&hook, vec![sub.clone()], Vec::new())?;
                return self.truth(&r);
            }
        }
        if let Value::Instance(_) = ty {
            if let Some(r) = self.dunder(ty, "__subclasscheck__", vec![sub.clone()])? {
                return self.truth(&r);
            }
        }
        Ok(false)
    }

    /// `dir(obj)`: the names its attributes go by, sorted.
    pub(crate) fn dir_of(&mut self, v: &Value) -> R<Value> {
        if let Value::Instance(_) = v {
            if let Some(r) = self.dunder(v, "__dir__", Vec::new())? {
                let mut names = self.iterate(&r)?;
                names.sort_by_key(py_str);
                return Ok(Value::list(names));
            }
        }
        let mut names: Vec<String> = Vec::new();
        let from_class = |c: &Rc<Class>, names: &mut Vec<String>| {
            for k in std::iter::once(c.clone()).chain(c.mro_list()) {
                names.extend(k.attrs.borrow().keys().map(|s| s.to_string()));
                names.extend(super::eval::class_slots(&k).iter().map(|s| s.to_string()));
            }
        };
        match v {
            Value::Instance(i) => {
                names.extend(i.keys().iter().map(|s| s.to_string()));
                from_class(&i.class, &mut names);
                names.extend(["__class__", "__repr__", "__str__"].map(String::from));
                if super::eval::instances_have_dict(&i.class) {
                    names.push("__dict__".to_string());
                }
                if let Some(base) = &i.class.builtin_base {
                    names.extend(super::methods::type_members(base).map(String::from));
                }
            }
            Value::Class(c) => {
                from_class(c, &mut names);
                names.extend(["__name__", "__qualname__", "__mro__", "__bases__", "__dict__", "__doc__"].map(String::from));
            }
            Value::Module(m) => {
                let m = m.clone();
                if let Some(env) = self.module_envs.get(m.as_ref()) {
                    names.extend(env.vars.borrow().pairs().into_iter().map(|(k, _)| k.to_string()));
                } else if let Some(h) = self.host_modules.get(m.as_ref()) {
                    names.extend(h.names());
                } else {
                    names.extend(super::modules::exports(&m).into_iter().map(String::from));
                }
            }
            other => {
                // A built-in type, or a value of one: its methods and special
                // methods, and what every object has.
                let ty: Option<&str> = match other {
                    Value::Builtin(b) if b.as_ref() == "object" || super::builtins::is_type_name(b) => Some(b),
                    Value::Builtin(_) => None,
                    v => super::methods::builtin_type(v),
                };
                if let Some(ty) = ty {
                    names.extend(super::methods::type_members(ty).map(String::from));
                    names.extend(OBJECT_NAMES.iter().map(|s| s.to_string()));
                }
                if matches!(other, Value::Int(_) | Value::Bool(_) | Value::Big(_)) {
                    names.extend(["real", "imag", "numerator", "denominator"].map(String::from));
                }
                if let Value::Float(_) = other {
                    names.extend(["real", "imag"].map(String::from));
                }
            }
        }
        names.sort();
        names.dedup();
        Ok(Value::list(names.into_iter().map(Value::str).collect()))
    }

    /// `isinstance(v, ty)` once the plain answer was no: a metaclass's `__instancecheck__`.
    pub(crate) fn instance_hook(&mut self, v: &Value, ty: &Value) -> R<bool> {
        match ty {
            Value::Tuple(t) => {
                for x in t.iter() {
                    if self.instance_hook(v, x)? {
                        return Ok(true);
                    }
                }
                Ok(false)
            }
            Value::Class(c) => match self.meta_method(c, "__instancecheck__") {
                Some(h) => {
                    let r = self.call_value(&h, vec![v.clone()], Vec::new())?;
                    self.truth(&r)
                }
                None => Ok(false),
            },
            // `isinstance(x, int | str)`: an object that answers for itself.
            Value::Instance(_) => match self.dunder(ty, "__instancecheck__", vec![v.clone()])? {
                Some(r) => self.truth(&r),
                None => Ok(false),
            },
            _ => Ok(false),
        }
    }

    /// Whether `claimed`, a class or a built-in type, is `ty` (or one in
    /// a tuple of them) or a subclass of it.
    pub(crate) fn type_matches(&self, claimed: &Value, ty: &Value) -> bool {
        match (claimed, ty) {
            (_, Value::Tuple(t)) => t.iter().any(|x| self.type_matches(claimed, x)),
            (Value::Class(c), _) => self.class_matches(c, ty),
            (Value::Builtin(a), Value::Builtin(b)) => {
                a == b
                    || b.as_ref() == "object"
                    || (a.as_ref() == "bool" && b.as_ref() == "int")
                    || (EXCEPTION_KINDS.contains(&a.as_ref()) && self.exception_is(b, a))
            }
            _ => false,
        }
    }

    fn class_matches(&self, c: &Rc<Class>, ty: &Value) -> bool {
        match ty {
            Value::Tuple(t) => t.iter().any(|x| self.class_matches(c, x)),
            Value::Class(other) => c.is_subclass_of(other),
            Value::Builtin(n) if n.as_ref() == "object" => true,
            Value::Builtin(n) if c.builtin_base.as_ref() == Some(n) => true,
            Value::Builtin(n) => c.exception_root.is_some() && self.exception_is(n, &c.name),
            _ => false,
        }
    }
}

/// A property somewhere in the class or its bases: attribute reads and
/// writes on its instances ask the class first.
pub(crate) const HAS_PROPERTY: u8 = 1;
/// `__setattr__` somewhere in the class or its bases.
pub(crate) const HAS_SETATTR: u8 = 2;
/// `__getattribute__` somewhere in the class or its bases: every attribute
/// read on an instance goes through it.
pub(crate) const HAS_GETATTRIBUTE: u8 = 4;
/// An attribute whose class defines `__get__`, `__set__` or `__delete__`
/// somewhere in the class or its bases: reads and writes ask it.
pub(crate) const HAS_DESCRIPTOR: u8 = 8;

/// Whether [v] is a descriptor object: an instance whose class defines
/// `__get__`, `__set__` or `__delete__`.
fn is_descriptor(v: &Value) -> bool {
    matches!(v, Value::Instance(i) if i.class.lookup("__get__").is_some() || i.class.lookup("__set__").is_some() || i.class.lookup("__delete__").is_some())
}

/// Whether setting or deleting [name] (to [value]) on a class changes how
/// its instances' attributes are looked up: a property, or a dunder.
fn shapes_lookup(name: &str, value: Option<&Value>) -> bool {
    name.starts_with("__") || matches!(value, Some(Value::Object(o)) if matches!(o.as_ref(), Object::Property { .. }))
}

impl Interp {
    /// What about a class decides its instances' attribute lookups, worked
    /// out once and again only after some class gains or loses a property
    /// or a dunder.
    pub(crate) fn class_traits(&self, c: &Class) -> u8 {
        if let Some((epoch, bits)) = c.traits.get() {
            if epoch == self.class_epoch {
                return bits;
            }
        }
        let mut bits = 0;
        let mro = c.mro_list();
        for k in std::iter::once(c).chain(mro.iter().map(|r| r.as_ref())) {
            for (name, v) in k.attrs.borrow().iter() {
                if let Value::Object(o) = v {
                    if matches!(o.as_ref(), Object::Property { .. }) {
                        bits |= HAS_PROPERTY;
                    }
                }
                if name.as_ref() == "__setattr__" {
                    bits |= HAS_SETATTR;
                }
                if name.as_ref() == "__getattribute__" {
                    bits |= HAS_GETATTRIBUTE;
                }
                if is_descriptor(v) {
                    bits |= HAS_DESCRIPTOR;
                }
            }
        }
        c.traits.set(Some((self.class_epoch, bits)));
        bits
    }
}

/// Mark every function [v] holds as defined in [class], for `super()`.
fn own(v: &Value, class: &Rc<Class>) {
    match v {
        Value::Function(f) => {
            if f.owner.borrow().is_none() {
                *f.owner.borrow_mut() = Some(Rc::downgrade(class));
            }
        }
        Value::Object(o) => match o.as_ref() {
            Object::StaticMethod(f) | Object::ClassMethod(f) => own(f, class),
            Object::Property { get, set } => {
                own(get, class);
                own(set, class);
            }
            _ => {}
        },
        _ => {}
    }
}

/// Python's C3 linearisation: the order attributes are looked for in, after
/// the class itself, for a class with these bases. None when the bases
/// cannot be put in one order consistent with each of theirs.
fn c3_order(bases: &[Rc<Class>]) -> Option<Vec<Rc<Class>>> {
    let mut seqs: Vec<Vec<Rc<Class>>> =
        bases.iter().map(|b| std::iter::once(b.clone()).chain(b.mro_list()).collect()).collect();
    seqs.push(bases.to_vec());
    let mut out: Vec<Rc<Class>> = Vec::new();
    loop {
        seqs.retain(|s| !s.is_empty());
        if seqs.is_empty() {
            return Some(out);
        }
        // The first head that is in no other list's tail.
        let next = seqs.iter().map(|s| s[0].clone()).find(|c| !seqs.iter().any(|s| s[1..].iter().any(|x| Rc::ptr_eq(x, c))))?;
        for s in &mut seqs {
            if Rc::ptr_eq(&s[0], &next) {
                s.remove(0);
            }
        }
        out.push(next);
    }
}

fn identity(v: &Value) -> i64 {
    let p = match v {
        Value::List(l) => Rc::as_ptr(l) as *const u8 as usize,
        Value::Dict(d) => Rc::as_ptr(d) as *const u8 as usize,
        Value::Set(s) => Rc::as_ptr(s) as *const u8 as usize,
        Value::Class(c) => Rc::as_ptr(c) as *const u8 as usize,
        Value::Instance(i) => Rc::as_ptr(i) as *const u8 as usize,
        Value::Function(f) => Rc::as_ptr(f) as *const u8 as usize,
        Value::Object(o) => Rc::as_ptr(o) as *const u8 as usize,
        Value::Tuple(t) => Rc::as_ptr(t) as *const u8 as usize,
        Value::Str(s) => Rc::as_ptr(s) as *const u8 as usize,
        Value::Bytes(b) => Rc::as_ptr(b) as *const u8 as usize,
        Value::Big(b) => Rc::as_ptr(b) as *const u8 as usize,
        Value::Exception(e) => Rc::as_ptr(e) as *const u8 as usize,
        Value::Match(m) => Rc::as_ptr(m) as *const u8 as usize,
        Value::HostFunction(f) => Rc::as_ptr(f) as *const u8 as usize,
        Value::ModuleFunction(f) => Rc::as_ptr(f) as *const u8 as usize,
        _ => 0,
    };
    (p >> 3) as i64
}

fn kwarg(kwargs: &[(Rc<str>, Value)], name: &str) -> Option<Value> {
    kwargs.iter().find(|(k, _)| k.as_ref() == name).map(|(_, v)| v.clone())
}

/// `'v' ` when [d] is the attribute `v` of [obj]'s class (or a class before
/// it), for an error message; empty when it is found nowhere.
fn descriptor_name(d: &Rc<Instance>, obj: &Value) -> String {
    let Value::Instance(o) = obj else { return String::new() };
    let mro = o.class.mro_list();
    std::iter::once(&o.class)
        .chain(mro.iter())
        .find_map(|c| c.attrs.borrow().iter().find(|(_, v)| matches!(v, Value::Instance(i) if Rc::ptr_eq(i, d))).map(|(k, _)| format!("'{k}' ")))
        .unwrap_or_default()
}

impl Interp {
    /// `C.__bases__ = (A, B)`: new bases and the resolution order they make,
    /// for [c] and every class deriving from it, as CPython reorders them.
    /// typing does it to a generic NamedTuple.
    pub(crate) fn set_class_bases(&mut self, c: &Rc<Class>, value: &Value) -> R<()> {
        let Value::Tuple(items) = value else {
            return Err(self.error(format!("can only assign tuple to {}.__bases__, not {}", c.name, value.type_name()), "TypeError"));
        };
        if items.is_empty() {
            return Err(self.error(format!("can only assign non-empty tuple to {}.__bases__, not ()", c.name), "TypeError"));
        }
        let mut bases = Vec::with_capacity(items.len());
        for item in items.iter() {
            match item {
                Value::Class(b) => {
                    if b.is_subclass_of(c) {
                        return Err(self.error("a __bases__ item causes an inheritance cycle", "TypeError"));
                    }
                    if bases.iter().any(|have: &Rc<Class>| Rc::ptr_eq(have, b)) {
                        return Err(self.error(format!("duplicate base class {}", b.name), "TypeError"));
                    }
                    if b.builtin_base != c.builtin_base && b.builtin_base.is_some() {
                        return Err(self.error(format!("__bases__ assignment: '{}' object layout differs from '{}'", b.name, c.name), "TypeError"));
                    }
                    bases.push(b.clone());
                }
                Value::Builtin(n) if n.as_ref() == "object" || c.builtin_base.as_deref() == Some(n.as_ref()) => {}
                other => {
                    return Err(self.error(format!("{}.__bases__ must be tuple of classes, not '{}'", c.name, other.type_name()), "TypeError"));
                }
            }
        }
        let Some(mro) = c3_order(&bases) else {
            let names: Vec<&str> = bases.iter().map(|b| b.name.as_ref()).collect();
            return Err(self.error(format!("Cannot create a consistent method resolution order (MRO) for bases {}", names.join(", ")), "TypeError"));
        };
        *c.bases.borrow_mut() = bases;
        *c.mro.borrow_mut() = mro;
        // The classes made from it, oldest first, so each reorders over its bases' new orders.
        let derived: Vec<Rc<Class>> =
            self.classes.iter().filter_map(std::rc::Weak::upgrade).filter(|k| !Rc::ptr_eq(k, c) && k.is_subclass_of(c)).collect();
        for k in derived {
            if let Some(order) = c3_order(&k.base_list()) {
                *k.mro.borrow_mut() = order;
            }
        }
        self.class_epoch += 1;
        Ok(())
    }

    /// `cls.__new__(cls, *args)` for a class deriving from a built-in type
    /// (the base's `__new__`), or `object.__new__(cls)`: an instance with no
    /// attributes, and for the first its built-in value made from [args].
    pub(crate) fn new_instance_of(&mut self, c: &Rc<Class>, args: &[Value], kwargs: &[(Rc<str>, Value)]) -> R<Value> {
        let inst = Rc::new(Instance::new(c.clone()));
        self.track_instance(&inst);
        if let Some(base) = c.builtin_base.clone() {
            let payload = self.new_payload(&base, args, kwargs)?;
            inst.set_payload(payload);
        }
        Ok(Value::Instance(inst))
    }

    /// The value a built-in base's `__new__` makes: an empty container for
    /// dict, list and set (their `__init__` fills it), else the base called
    /// with [args], `str(x)` or `int(x, 16)`.
    pub(crate) fn new_payload(&mut self, base: &str, args: &[Value], kwargs: &[(Rc<str>, Value)]) -> R<Value> {
        Ok(match base {
            "list" => Value::list(Vec::new()),
            "dict" => Value::new_dict(DictMap::default()),
            "set" => Value::new_set(KeySet::default()),
            _ => match self.call_builtin(base, args, kwargs)? {
                // `int(x)` of an instance of an int subclass hands back that instance's value.
                Value::Instance(i) if i.payload().is_some() => i.payload().cloned().unwrap(),
                v => v,
            },
        })
    }

    /// A built-in base's `__init__` on [payload]: a list takes the items of
    /// its argument, a set its members, a dict its pairs and keywords. An
    /// immutable value was made whole by `__new__`, so it takes nothing.
    pub(crate) fn builtin_init(&mut self, payload: &Value, args: &[Value], kwargs: &[(Rc<str>, Value)]) -> R<()> {
        let ty = payload.static_type_name();
        if mutable_base(ty) && args.len() > 1 {
            return Err(self.error(format!("{ty} expected at most 1 argument, got {}", args.len()), "TypeError"));
        }
        match payload {
            Value::List(l) => {
                if !kwargs.is_empty() {
                    return Err(self.error("list() takes no keyword arguments", "TypeError"));
                }
                let items = match args.first() {
                    Some(a) => self.iterate(a)?,
                    None => Vec::new(),
                };
                *l.borrow_mut() = items;
            }
            Value::Dict(d) => {
                self.dict_method(d, "update", args, kwargs)?;
            }
            Value::Set(s) => {
                if !kwargs.is_empty() {
                    return Err(self.error("set() takes no keyword arguments", "TypeError"));
                }
                let mut keys = KeySet::default();
                if let Some(a) = args.first() {
                    for v in self.iterate(a)? {
                        keys.insert(self.hashable(&v)?);
                    }
                }
                *s.borrow_mut() = keys;
            }
            _ => {}
        }
        Ok(())
    }
}
