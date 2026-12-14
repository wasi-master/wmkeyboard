#!/usr/bin/env python3
"""Writes AssistantSettingsTable.kt: every settings row the Settings assistant may change.

The settings screens already say everything the assistant has to know about a
row: which string is its title, which field it reads, which repository setter
it calls, and the options or the range it takes. This reads them back out of
the Compose code, so the assistant's reach follows the screens instead of a
list kept by hand.

    python3 scripts/build_assistant_settings.py          # rewrite the table
    python3 scripts/build_assistant_settings.py --check  # say whether it is stale
    python3 scripts/build_assistant_settings.py --why    # list the rows left out, and why

Run it after adding or changing settings rows. A row left out is no error:
the assistant still finds it, explains it and opens it, it only cannot propose
a value. What goes in has to be dull on purpose:

- a ToggleSetting, SliderSetting or ChoiceSetting titled by one string
  resource, reading one plain field of KeyboardSettings;
- whose change is `scope.launch { repository.setX(it) }` and nothing more. A
  row that also asks for a permission, starts a download, opens a dialog or
  clears something is thereby left out;
- and which is not in BLOCKED: nothing about locks, keys, accounts, servers,
  backup, sync, remote control or who may reach the keyboard.
"""
import collections
import os
import re
import sys

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
SCREENS = "app/src/main/java/com/wasimaster/wmkeyboard/app/"
OUT = SCREENS + "assistant/AssistantSettingsTable.kt"
REPOSITORY = "core/settings/src/main/java/com/wasimaster/wmkeyboard/core/settings/SettingsRepository.kt"
PER_OBJECT = 50

# Screens whose rows are never proposed.
BLOCKED_FILES = re.compile(
    r"^(AppLock|Backup|PhoneSync|Automation|Shell|PluginScreens|AddonScreens|ServerSettings|NetworkActivity"
    r"|KdeConnect|WmPass|Vault|HomeAssistant|SmartHome|DebugLog|Update|GoogleLibraries|FeatureLibraries)",
)
# Setters never proposed, wherever their row is.
BLOCKED_SETTERS = re.compile(
    r"Lock(?!s?Key)|Password|Passphrase|Credential|Secret|Token|ApiKey|Biometric|Encrypt|Certificate"
    r"|Backup|Sync|Automation|Shizuku|Root|Shell|Remote|Server|Url|Endpoint|Account|Plugin"
    r"|Share[A-Z]?\w*Activity|Debug|Update(?:Check|s)|Delete(?:Originals|After)|AiMcp|AiToolsAllow"
    r"|SettingsHistory|EditsImported|SecureFields|CatchScreenshots|TrackpadMouse|SettingsAssistant|Kde|WmPass|Vault|HomeAssistant|SmartHome|DirectBoot|VerifyChecksums|OnyxPen",
)
# Setters of the settings AssistantSettings.kt lists by hand, under names of their own.
HAND = "assistant/AssistantSettings.kt"

PREFIXES = ("com.wasimaster.",)


# ---- a very small Kotlin reader ---------------------------------------------

def end_string(s, i):
    if s.startswith('"""', i):
        j = s.find('"""', i + 3) + 3
        while j < len(s) and s[j] == '"':
            j += 1
        return j
    quote, j = s[i], i + 1
    while j < len(s) and s[j] != quote:
        if s[j] == "\\":
            j += 2
        elif quote == '"' and s.startswith("${", j):
            j = end_block(s, j + 1)
        elif s[j] == "\n":
            return j
        else:
            j += 1
    return j + 1


def end_block(s, i):
    """The index just past the bracket that closes the one at [i]."""
    depth = 0
    while i < len(s):
        c = s[i]
        if c in "\"'":
            i = end_string(s, i)
            continue
        if c in "({[":
            depth += 1
        elif c in ")}]":
            depth -= 1
            if depth == 0:
                return i + 1
        i += 1
    return i


def without_comments(s):
    """[s] with every comment blanked, so offsets and line numbers hold."""
    out, i = [], 0
    while i < len(s):
        if s[i] in "\"'":
            j = end_string(s, i)
            out.append(s[i:j])
        elif s.startswith("//", i):
            j = s.find("\n", i)
            j = len(s) if j < 0 else j
            out.append(" " * (j - i))
        elif s.startswith("/*", i):
            depth, j = 1, i + 2
            while depth and j < len(s):
                if s.startswith("/*", j):
                    depth, j = depth + 1, j + 2
                elif s.startswith("*/", j):
                    depth, j = depth - 1, j + 2
                else:
                    j += 1
            out.append(re.sub(r"[^\n]", " ", s[i:j]))
        else:
            j = i + 1
            out.append(s[i])
        i = j
    return "".join(out)


def split(s, sep=","):
    """[s] cut at each top-level [sep]."""
    parts, depth, i, start = [], 0, 0, 0
    while i < len(s):
        c = s[i]
        if c in "\"'":
            i = end_string(s, i)
            continue
        if c in "({[":
            depth += 1
        elif c in ")}]":
            depth -= 1
        elif c == sep and depth == 0:
            parts.append(s[start:i].strip())
            start = i + 1
        i += 1
    if s[start:].strip():
        parts.append(s[start:].strip())
    return parts


def flat(s):
    return re.sub(r"\s+", " ", s).strip()


# ---- what the project declares ----------------------------------------------

def sources(folder, suffix):
    """Every file under a module's src/main/[folder], as a path from the root."""
    found = []
    for top in ("app", "core", "feature"):
        for at, folders, files in os.walk(os.path.join(ROOT, top)):
            folders[:] = [f for f in folders if f not in ("build", "cpp", "assets") and not f.startswith(".")]
            inside = os.path.relpath(at, ROOT)
            if os.path.join("src", "main", folder) + os.sep in inside + os.sep:
                found += [os.path.join(inside, f) for f in files if f.endswith(suffix)]
    return sorted(found)


class Project:
    def __init__(self):
        self.files = {}
        for path in sources("java", ".kt"):
            if path == OUT:
                continue
            with open(os.path.join(ROOT, path), encoding="utf-8") as f:
                self.files[path] = without_comments(f.read())
        self.packages = {p: (re.search(r"^package (\S+)", s, re.M) or [None, ""])[1] for p, s in self.files.items()}
        self.props = {}
        self.enums = {}
        self.setters = {}
        self.consts = collections.defaultdict(list)
        for path, s in self.files.items():
            self._classes(path, s)
            self._enums(path, s)
            for m in re.finditer(r"\bva[lr] (\w+)(?:: [\w.<>]+)? = ([^\n]+)", s):
                self.consts[m.group(1)].append((path, m.group(2).strip()))
            if path.startswith("core/settings/"):
                self._setters(path, s)
        self._computed()
        self.strings = {}
        for path in sources(os.path.join("res", "values"), ".xml"):
            with open(os.path.join(ROOT, path), encoding="utf-8") as f:
                for m in re.finditer(r'<string name="(\w+)"[^>]*>(.*?)</string>', f.read(), re.S):
                    text = re.sub(r"<[^>]+>", "", m.group(2)).replace("\\'", "'").replace('\\"', '"')
                    self.strings.setdefault(m.group(1), text.replace("&lt;", "<").replace("&amp;", "&"))

    def _classes(self, path, s):
        for m in re.finditer(r"\bclass (\w+)(?:<[^>]*>)?\s*(?:internal constructor|private constructor)?\s*\(", s):
            end = end_block(s, m.end() - 1)
            found = {}
            for arg in split(s[m.end():end - 1]):
                arg = re.sub(r"@[\w:.]+(\([^)]*\))?\s*", "", arg)
                p = re.match(r"(?:(?:override|internal|private|public) )*va[lr] (\w+)\s*:\s*([^=]+?)\s*(=.*)?$", arg, re.S)
                if p:
                    found[p.group(1)] = flat(p.group(2))
            self.props.setdefault(m.group(1), []).append(found)

    def _computed(self):
        """KeyboardSettings' own `val x: T get() = …`, read like its fields."""
        s = self.files[REPOSITORY]
        i = end_block(s, s.index("(", re.search(r"\bclass KeyboardSettings\b", s).start()))
        while s[i] in " \n":
            i += 1
        if s[i] == "{":
            for m in re.finditer(r"\bval (\w+): (\w+\??)\s+get\(\)", s[i:end_block(s, i)]):
                self.props["KeyboardSettings"][0].setdefault(m.group(1), m.group(2))

    def _enums(self, path, s):
        for m in re.finditer(r"^( *)((?:\w+ )*)enum class (\w+)", s, re.M):
            start = s.index("{", m.end())
            # A constructor's own brackets come before the body's.
            paren = s.find("(", m.end())
            if 0 <= paren < start:
                start = s.index("{", end_block(s, paren))
            body = split(s[start + 1:end_block(s, start) - 1], ";")
            names = [n for n in (re.match(r"(?:@\w+(?:\([^)]*\))?\s*)*(\w+)", x) for x in split(body[0] if body else "")) if n]
            self.enums.setdefault(m.group(3), []).append(
                (self.packages[path], len(m.group(1)), "private" in m.group(2), [n.group(1) for n in names], path, flat(s[m.start():end_block(s, start)])),
            )

    def _setters(self, path, s):
        for m in re.finditer(r"^( *)((?:\w+ )*)suspend fun (SettingsRepository\.)?((?:set|update)\w+)\(", s, re.M):
            if not m.group(3) and path != REPOSITORY:
                continue
            params = split(s[m.end():end_block(s, m.end() - 1) - 1])
            imported = None if not m.group(3) else self.packages[path] + "." + m.group(4)
            self.setters.setdefault(m.group(4), []).append((m.group(2), params, imported))

    def type_of(self, path):
        kind = "KeyboardSettings"
        for step in path.split(".")[1:]:
            if kind.endswith("?"):
                return None
            for found in self.props.get(kind.split(".")[-1], []):
                if step in found:
                    kind = found[step]
                    break
            else:
                return None
        return kind

    def number(self, expr, path, seen=()):
        """[expr] as a number, following constants; None when it is not a plain one."""
        expr = re.sub(r"\.(toFloat|toInt)\(\)$", "", expr.strip())
        m = re.match(r"^(-?[\d_]+(?:\.\d+)?)[fFL]?$", expr)
        if m:
            return float(m.group(1).replace("_", ""))
        m = re.match(r"^([\w.]+)\.(first|last|start|endInclusive)$", expr)
        if m:
            bounds = self.range(m.group(1), path, seen)
            return bounds and bounds[0 if m.group(2) in ("first", "start") else 1]
        value = self.constant(expr, path, seen)
        return None if value is None else self.number(value[1], value[0], seen + (expr,))

    def range(self, expr, path, seen=()):
        expr = expr.strip()
        if ".." in expr:
            low, high = expr.split("..", 1)
            low, high = self.number(low, path, seen), self.number(high, path, seen)
            return None if low is None or high is None else (low, high)
        value = self.constant(expr, path, seen)
        return None if value is None else self.range(value[1], value[0], seen + (expr,))

    def constant(self, expr, path, seen):
        """Where `Owner.NAME` or `NAME` is declared: its file and its value."""
        if expr in seen or not re.match(r"^[\w.]+$", expr):
            return None
        parts = expr.split(".")
        found = self.consts.get(parts[-1], [])
        if len(parts) > 1:
            owner = parts[-2]
            owned = [c for c in found if re.search(r"\b(?:object|class) " + owner + r"\b", self.files[c[0]])]
            if owner == "Companion" or not owned:
                return None
            found = owned
        here = [c for c in found if c[0] == path]
        found = here or found
        return found[0] if len({c[1] for c in found}) == 1 else None


# ---- the rows ----------------------------------------------------------------

ORDER = {
    "Toggle": ["title", "subtitle", "checked", "info"],
    "Slider": ["title", "subtitle", "value", "range", "display"],
    "Choice": ["title", "subtitle", "info", "options", "selected"],
}


def calls(project):
    for path in sorted(project.files):
        if not path.startswith(SCREENS):
            continue
        s = project.files[path]
        for m in re.finditer(r"\b(Toggle|Slider|Choice)Setting\(", s):
            if re.search(r"(fun|>)\s*$", s[max(0, m.start() - 8):m.start()]):
                continue
            end = end_block(s, m.end() - 1)
            args, unnamed = {}, []
            for arg in split(s[m.end():end - 1]):
                named = re.match(r"^(\w+)\s*=(?!=)\s*(.*)$", arg, re.S)
                if named:
                    args[named.group(1)] = named.group(2)
                else:
                    unnamed.append(arg)
            for name, arg in zip(ORDER[m.group(1)], unnamed):
                args.setdefault(name, arg)
            tail = re.match(r"\s*\{", s[end:])
            if tail:
                start = end + tail.end() - 1
                args["onChange"] = s[start + 1:end_block(s, start) - 1]
            elif args.get("onChange", "").startswith("{"):
                args["onChange"] = args["onChange"][1:-1]
            yield path, s, m.start(), m.group(1), args


class Skip(Exception):
    pass


def function_start(s, at):
    return max([0] + [m.start() for m in re.finditer(r"^(?:(?:internal|private) )?fun ", s[:at], re.M)])


def local(s, at, name):
    """The initialiser of the nearest `val name = …` above [at] in its function."""
    start = function_start(s, at)
    found = [m for m in re.finditer(r"\bval " + name + r" = ", s[start:at])]
    if not found:
        return None
    i = start + found[-1].end()
    j = i
    while j < len(s) and s[j] != "\n":
        j = end_block(s, j) if s[j] in "({[" else end_string(s, j) if s[j] in "\"'" else j + 1
    return s[i:j].strip()


def reading(s, at, expr):
    """`(negated, "a.b", as float)` for an expression that reads one settings field."""
    expr = flat(expr)
    m = re.match(r"^settings\.watch \{ (?:(\w+) -> )?(!?)(\w+)((?:\.\w+)+) \}(\.toFloat\(\))?$", expr)
    if m:
        return (bool(m.group(2)), m.group(4)[1:], bool(m.group(5))) if m.group(3) == (m.group(1) or "it") else None
    m = re.match(r"^(!?)(\w+)((?:\.\w+)*?)(\.toFloat\(\))?$", expr)
    if not m or m.group(2) in ("settings", "it"):
        return None
    value = local(s, at, m.group(2))
    if value is None or not value.startswith("settings.watch"):
        return None
    inner = reading(s, at, value)
    if inner is None or (m.group(3) and (inner[0] or inner[2])):
        return None
    return inner[0] != bool(m.group(1)), inner[1] + m.group(3), inner[2] or bool(m.group(4))


class Reader:
    def __init__(self, project):
        self.project = project
        self.imports = set()

    def string_res(self, s, at, expr, depth=0):
        """`R.string.x` or `CommonR.string.x` behind [expr], or None."""
        expr = flat(expr)
        m = re.match(r"^(?:stringResource|context\.getString)\( ?([\w.]+)\.string\.(\w+),? ?\)$", expr) or \
            re.match(r"^([\w.]+)\.string\.(\w+)$", expr)
        if m:
            owner = m.group(1)
            if owner.endswith(".R"):
                return f"{owner}.string.{m.group(2)}"
            found = re.search(r"^import (com\.wasimaster\.\S+\.R)" + ("" if owner == "R" else " as " + owner) + r"$", s, re.M)
            if not found:
                return None
            full = found.group(1)
            if full == "com.wasimaster.wmkeyboard.R":
                return f"R.string.{m.group(2)}"
            if full == "com.wasimaster.wmkeyboard.common.R":
                return f"CommonR.string.{m.group(2)}"
            return f"{full}.string.{m.group(2)}"
        if re.match(r"^\w+$", expr) and depth == 0:
            value = local(s, at, expr)
            return None if value is None else self.string_res(s, at, value, 1)
        return None

    def qualified(self, s, path, kind):
        """The full name of enum [kind] (`Outer.Inner` when nested) and its constants."""
        short = kind.split(".")[-1]
        for package, indent, private, names, where, body in self.project.enums.get(short, []):
            if private:
                continue
            if kind.startswith(PREFIXES):
                if kind.startswith(package + "."):
                    return kind, names, body
                continue
            if indent == 0:
                return f"{package}.{short}", names, body
            if "." in kind:
                return f"{package}.{kind}", names, body
        raise Skip(f"enum {kind}")

    def options(self, s, at, path, expr, kind):
        full, names, body = self.qualified(s, path, kind)
        expr = flat(expr)
        if re.match(r"^\w+$", expr):
            expr = flat(local(s, at, expr) or "")
        listed = re.match(r"^listOf\((.*)\)$", expr)
        if listed:
            found = []
            for part in split(listed.group(1)):
                m = re.match(r"^([\w.]+)\.(\w+) to (.+)$", part)
                if not m or m.group(2) not in names:
                    raise Skip("options " + part[:80])
                label = self.string_res(s, at, m.group(3))
                found.append((m.group(2), label or "0"))
            return full, found
        mapped = re.match(r"^([\w.]+)\.entries ?\.map \{ (?:(\w+) -> )?(\w+) to (.*) \}$", expr)
        if not mapped or mapped.group(3) != (mapped.group(2) or "it"):
            raise Skip("options " + expr[:100])
        label = mapped.group(4)
        if re.match(r"^stringResource\( ?" + mapped.group(3) + r"\.labelRes ?\)$", label):
            if "labelRes" not in body:
                raise Skip("labelRes")
            return full, None
        m = re.match(r"^stringResource\( ?(\w+)\(" + mapped.group(3) + r"\) ?\)$", label)
        if m:
            f = re.search(r"\bfun " + m.group(1) + r"\(", s)
            if not f:
                raise Skip("label " + m.group(1))
            tail = s[end_block(s, f.end() - 1):]
            label = flat(tail[tail.index("{"):end_block(tail, tail.index("{"))])
        found = dict()
        for m in re.finditer(r"([\w., ]+?) -> (?:stringResource\( ?)?([\w.]+\.string\.\w+)", label):
            for constant in m.group(1).split(","):
                found[constant.strip().split(".")[-1]] = self.string_res(s, at, m.group(2))
        if set(found) != set(names) or None in found.values():
            raise Skip("labels " + label[:80])
        return full, [(n, found[n]) for n in names]

    def display(self, s, at, expr):
        """`(scale, unit, label of 0)` behind a slider's readout."""
        body = flat(expr)
        m = re.match(r"^\{ (?:(\w+) -> )?(.*) \}$", body)
        if not m:
            raise Skip("display " + body[:80])
        body = m.group(2)
        if m.group(1):
            body = re.sub(r"\b" + m.group(1) + r"\b", "it", body)
        zero = "0"
        m = re.match(r"^val (\w+) = (it\.(?:roundToInt|toInt)\(\)|\(it \* 100\)\.(?:roundToInt|toInt)\(\)) (if .*)$", body)
        if m:
            body = re.sub(r"\b" + m.group(1) + r"\b", lambda _: m.group(2), m.group(3))
        m = re.match(r"^if \((?:\(it \* 100\)\.|it\.)(?:roundToInt|toInt)\(\) == 0\) (\w+) else (.*)$", body)
        if m:
            zero = self.string_res(s, at, m.group(1))
            if zero is None:
                raise Skip("zero " + m.group(1))
            body = m.group(2)
        shown = r"(it|\(it \* 100\))\.(?:roundToInt|toInt)\(\)"
        m = re.match(r"^" + shown + r"\.toString\(\)$", body) or re.match(r'^"\$\{it\.toInt\(\)\}( \w+)"$', body)
        if m:
            if m.group(1).startswith(" "):
                return 1, m.group(1).strip(), zero
            return (100 if "100" in m.group(1) else 1), "", zero
        m = re.match(r'^(\w+)\.format\((?:' + shown + r'|(it)|("%\.[12]f"\.format\(it\)))\)$', body)
        res = None
        if m:
            res = self.string_res(s, at, m.group(1))
        else:
            m = re.match(r"^context\.(?:getString|safeString)\(([\w.]+), (?:" + shown + r"|(it)|(\x00))\)$", body)
            if m:
                res = self.string_res(s, at, m.group(1))
        if not m or res is None:
            raise Skip("display " + body[:100])
        text = self.project.strings.get(res.split(".")[-1], "")
        unit = re.sub(r"%(?:\d\$)?(?:\.\d)?[dfs]", "", text).replace("%%", "%").lstrip("+").strip()
        if "%" not in text or len(unit) > 12:
            raise Skip("format " + text)
        if m.group(2):
            return (100 if "100" in m.group(2) else 1), unit, zero
        return 0, unit, zero

    def row(self, path, s, at, kind, args):
        name = os.path.basename(path)
        if BLOCKED_FILES.match(name):
            raise Skip("blocked screen")
        change = flat(args.get("onChange", ""))
        m = re.match(r"^(?:(\w+) -> )?scope\.launch \{ repository\.(set\w+)\(([^{}]*)\) \}$", change)
        u = re.match(r"^(?:(\w+) -> )?scope\.launch \{ repository\.(update\w+) \{ it\.copy\((\w+) = (\w+)\) \} \}$", change)
        if not m and not u:
            raise Skip("does more than one write: " + change[:120])
        setter = (m or u).group(2)
        if BLOCKED_SETTERS.search(setter):
            raise Skip("blocked setter " + setter)
        title = self.string_res(s, at, args["title"]) if "string." in args["title"] else None
        if title is None:
            raise Skip("title " + flat(args["title"])[:60])
        read = reading(s, at, args.get({"Toggle": "checked", "Slider": "value", "Choice": "selected"}[kind], ""))
        if read is None:
            raise Skip("reads more than one field")
        negated, field, _ = read
        held = self.project.type_of("it." + field)
        if held is None:
            raise Skip("type of " + field)
        declared = self.project.setters.get(setter, [])
        if len(declared) != 1 or "private" in declared[0][0]:
            raise Skip("setter " + setter)
        _, params, imported = declared[0]
        if len([p for p in params if "=" not in p]) > 1:
            raise Skip("setter " + setter + " takes more")
        if u:
            if u.group(1) is None or u.group(4) != u.group(1) or kind != "Toggle":
                raise Skip("update " + change[:80])
            given, taken = u.group(4), "Boolean"
            write = f"r.{setter} {{ it.copy({u.group(3)} = v as Boolean) }}"
            unique = setter + "_" + u.group(3)
        else:
            given = re.sub(r"\b" + re.escape(m.group(1)) + r"\b", "it", m.group(3)) if m.group(1) else m.group(3)
            taken = flat(re.sub(r"^[^:]*:", "", params[0])) if params else ""
            taken = flat(taken.split("=")[0])
            write = None
            unique = setter
        pin = re.search(r"\bval pin = themePin\(settings\) \{ (it(?:\.\w+)+) \}\s*\n\s*$", s[:at])
        base = dict(title=title, setter=unique, field=field, imported=imported, pin=pin and pin.group(1), file=name)
        if kind == "Toggle":
            if held != "Boolean" or taken != "Boolean" or (not u and given not in ("it", "!it")):
                raise Skip(f"toggle of {held}, {given}: {taken}")
            base.update(kind="switch", read=("!" if negated else "") + "s." + field)
            base["write"] = write or f"r.{setter}({'!(v as Boolean)' if given.startswith('!') else 'v as Boolean'})"
            return base
        if negated:
            raise Skip("negated")
        if kind == "Choice":
            if given != "it":
                raise Skip("writes " + given)
            full, options = self.options(s, at, path, args.get("options", ""), held)
            base.update(kind="choice", options=options, enum=full, read=f"s.{field}.name", write=f"r.{setter}({full}.valueOf(v as String))")
            return base
        bounds = self.project.range(flat(args.get("range", "")), path)
        if bounds is None:
            raise Skip("range " + flat(args.get("range", ""))[:80])
        scale, unit, zero = self.display(s, at, args.get("display", ""))
        word = self.project.strings.get(zero.split(".")[-1], "").lower()
        base.update(unit=unit, zero="0" if zero == "0" else f'{zero} to "{word}"')
        if held == "Int" and given in ("it.toInt()", "it.roundToInt()") and taken == "Int":
            if scale != 1:
                raise Skip("scaled whole number")
            base.update(kind="number", bounds=(int(bounds[0]), int(bounds[1])), read="s." + field, write=f"r.{setter}(v as Int)")
            return base
        if held == "Float" and given == "it" and taken == "Float":
            if scale == 100:
                low, high = round(bounds[0] * 100), round(bounds[1] * 100)
                base.update(kind="percent", bounds=(low, high), read="s." + field, write=f"r.{setter}(v as Float)")
            else:
                base.update(kind="decimal", bounds=bounds, read="s." + field, write=f"r.{setter}(v as Float)")
            return base
        raise Skip(f"slider of {held}, {given}: {taken}")


def snake(setter):
    name = re.sub(r"^(set|update)", "", setter)
    return re.sub(r"(?<=[a-z0-9])(?=[A-Z])|(?<=[A-Z])(?=[A-Z][a-z])", "_", name).lower().replace("__", "_")


def collect():
    project = Project()
    reader = Reader(project)
    hand = project.files[SCREENS + HAND]
    taken = set(re.findall(r"\{ (set\w+)\(", hand))
    titles = set(re.findall(r"R\.string\.\w+", hand))
    rows, skipped = {}, []
    for path, s, at, kind, args in calls(project):
        try:
            row = reader.row(path, s, at, kind, args)
            if row["setter"] in taken:
                raise Skip("listed by hand")
            if row["title"] in titles:
                raise Skip("title listed by hand")
        except Skip as reason:
            line = s.count("\n", 0, at) + 1
            skipped.append(f"{os.path.basename(path)}:{line} {flat(args.get('title', ''))[:60]}: {reason}")
            continue
        before = rows.get(row["setter"])
        if before is None:
            rows[row["setter"]] = row
        elif before["title"] != row["title"]:
            before.setdefault("also", []).append(row["title"])
    # A title two settings share cannot say which of them a row is.
    owners = collections.Counter(r["title"] for r in rows.values())
    kept = []
    for row in rows.values():
        if owners[row["title"]] > 1:
            skipped.append(f"{row['file']} {row['title']}: shares its title")
        else:
            kept.append(row)
    return kept, skipped


# ---- the table ---------------------------------------------------------------

def number(value):
    return f"{value:g}f" if value != int(value) else f"{int(value)}f"


def declare(i, row):
    quoted = f'{i}, "{snake(row["setter"])}", {row["title"]}'
    unit = row.get("unit", "")
    tail = "" if row.get("zero", "0") == "0" else f", zero = {row['zero']}"
    if row["kind"] == "switch":
        return f"switch({quoted})"
    if row["kind"] == "number":
        return f'number({quoted}, {row["bounds"][0]}..{row["bounds"][1]}, "{unit}"{tail})'
    if row["kind"] == "percent":
        return f'percent({quoted}, {row["bounds"][0]}..{row["bounds"][1]}{tail})'
    if row["kind"] == "decimal":
        return f'decimal({quoted}, {number(row["bounds"][0])}..{number(row["bounds"][1])}, "{unit}"{tail})'
    if row["options"] is None:
        return f"choice({quoted}, {row['enum']}.entries.map {{ it.name to it.labelRes }})"
    options = "".join(f'\n                "{n}" to {label},' for n, label in row["options"])
    return f"choice(\n            {quoted},\n            listOf({options}\n            ),\n        )"


def render(rows):
    imports = sorted({r["imported"] for r in rows if r["imported"]} | {
        "com.wasimaster.wmkeyboard.R",
        "com.wasimaster.wmkeyboard.common.R as CommonR",
        "com.wasimaster.wmkeyboard.core.settings.KeyboardSettings",
        "com.wasimaster.wmkeyboard.core.settings.SettingsRepository",
        "com.wasimaster.wmkeyboard.core.theme.ThemeSpec",
    })
    chunks = [rows[i:i + PER_OBJECT] for i in range(0, len(rows), PER_OBJECT)]
    out = [
        "// Generated by scripts/build_assistant_settings.py from the settings screens. Do not edit.",
        '@file:Suppress("CyclomaticComplexMethod", "LongMethod", "MagicNumber", "MaxLineLength", "LargeClass")',
        "",
        "package com.wasimaster.wmkeyboard.app.assistant",
        "",
        *[f"import {name}" for name in imports],
        "",
        "/**",
        " * The settings rows the assistant may change besides the ones [AssistantSetting]",
        " * lists by hand: " + f"{len(rows)} rows, {PER_OBJECT} to an object so no method here grows past what",
        " * the runtime compiles.",
        " */",
        "internal object AssistantSettingsTable {",
        "    val all: List<AssistantSetting> by lazy(LazyThreadSafetyMode.PUBLICATION) {",
        "        listOf(" + ", ".join(f"AssistantRows{i}" for i in range(len(chunks))) + ").flatMap { it.settings() }",
        "    }",
        "}",
    ]
    for c, chunk in enumerate(chunks):
        out += ["", f"private object AssistantRows{c} : AssistantRows() {{", "    override fun settings() = listOf("]
        out += [f"        {declare(i, r)}," for i, r in enumerate(chunk)]
        out += ["    )", "", "    override fun read(row: Int, s: KeyboardSettings): Any = when (row) {"]
        out += [f"        {i} -> {r['read']}" for i, r in enumerate(chunk)]
        out += ["        else -> Unit", "    }", "", "    override suspend fun write(row: Int, r: SettingsRepository, v: Any) {", "        when (row) {"]
        out += [f"            {i} -> {r['write']}" for i, r in enumerate(chunk)]
        out += ["        }", "    }"]
        pins = [(i, r["pin"]) for i, r in enumerate(chunk) if r["pin"]]
        if pins:
            out += ["", "    override fun pin(row: Int, theme: ThemeSpec): Any? = when (row) {"]
            out += [f"        {i} -> {re.sub(r'^it', 'theme', p)}" for i, p in pins]
            out += ["        else -> null", "    }"]
        out += ["}"]
    return "\n".join(out) + "\n"


def main():
    rows, skipped = collect()
    if "--why" in sys.argv:
        print("\n".join(skipped))
        return
    if "--names" in sys.argv:
        for r in rows:
            print(snake(r["setter"]), r["kind"], r["title"], r.get("bounds", ""), r.get("unit", ""), r["file"])
        return
    text = render(rows)
    path = os.path.join(ROOT, OUT)
    if "--check" in sys.argv:
        stale = not os.path.exists(path) or open(path, encoding="utf-8").read() != text
        print("stale: run scripts/build_assistant_settings.py" if stale else "up to date")
        sys.exit(1 if stale else 0)
    with open(path, "w", encoding="utf-8") as f:
        f.write(text)
    print(f"{len(rows)} settings, {len(skipped)} rows left out")


if __name__ == "__main__":
    main()
