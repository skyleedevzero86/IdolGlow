import io
import os
import re
import subprocess
import tarfile
from collections import defaultdict
from dataclasses import dataclass, field

SOURCE_ROOTS = ("backend/src/test/kotlin", "backend/src/main/kotlin")
TEST_ANNOTATIONS = {"Test", "ParameterizedTest", "RepeatedTest", "TestFactory", "TestTemplate"}
FIXED_SOURCES = {"NullSource": 1, "EmptySource": 1, "NullAndEmptySource": 2}
WORD = re.compile(r"\w+")
END = ("end", "")


class InputError(Exception):
    pass


def skip_comment(text, i):
    if text.startswith("//", i):
        end = text.find("\n", i)
        return len(text) if end < 0 else end
    depth = 0
    while i < len(text):
        if text.startswith("/*", i):
            depth, i = depth + 1, i + 2
        elif text.startswith("*/", i):
            depth, i = depth - 1, i + 2
            if depth == 0:
                return i
        else:
            i += 1
    return i


def read_quoted(text, i):
    quote = '"""' if text.startswith('"""', i) else text[i]
    j = i + len(quote)
    while j < len(text):
        if len(quote) == 1 and text[j] == "\\":
            j += 2
        elif quote != "'" and text.startswith("${", j):
            j = skip_template(text, j + 2)
        elif text.startswith(quote, j):
            while len(quote) == 3 and text.startswith(quote, j + 1):
                j += 1
            return j + len(quote), text[i + len(quote):j]
        else:
            j += 1
    raise InputError("소스에 닫히지 않은 문자열이 있습니다")


def next_token(text, i):
    char = text[i]
    if char.isspace():
        return i + 1, None
    if text.startswith("//", i) or text.startswith("/*", i):
        return skip_comment(text, i), None
    if char in "\"'":
        end, value = read_quoted(text, i)
        return end, ("str", value)
    if char == "`":
        end = text.index("`", i + 1)
        return end + 1, ("id", text[i + 1:end])
    word = WORD.match(text, i)
    if word:
        return word.end(), ("num" if char.isdigit() else "id", word.group())
    return i + 1, ("p", char)


def skip_template(text, i):
    depth = 1
    while i < len(text) and depth:
        i, token = next_token(text, i)
        depth += (token == ("p", "{")) - (token == ("p", "}"))
    return i


def tokenize(text):
    tokens, i = [], 0
    while i < len(text):
        i, token = next_token(text, i)
        if token:
            tokens.append(token)
    return tokens


def at(tokens, i):
    return tokens[i] if i < len(tokens) else END


def depth_change(token):
    if token[0] != "p":
        return 0
    return (token[1] in "([{") - (token[1] in ")]}")


def group_end(tokens, i):
    depth = 0
    for j in range(i, len(tokens)):
        depth += depth_change(tokens[j])
        if depth == 0:
            return j + 1
    return len(tokens)


def split_top(tokens):
    parts, depth = [[]], 0
    for token in tokens:
        depth += depth_change(token)
        if token == ("p", ",") and depth == 0:
            parts.append([])
        else:
            parts[-1].append(token)
    return [part for part in parts if part]


def arguments(tokens):
    named, positional = {}, []
    for part in split_top(tokens):
        if len(part) > 2 and part[0][0] == "id" and part[1] == ("p", "="):
            named[part[0][1]] = part[2:]
        else:
            positional.append(part)
    return named, positional


@dataclass
class SourceFile:
    tokens: list
    package: str = ""
    imports: set = field(default_factory=set)


@dataclass
class SourceClass:
    name: str
    fqcn: str
    file: SourceFile
    supers: list
    methods: list = field(default_factory=list)
    nested: bool = False


@dataclass
class Method:
    name: str
    annotations: list
    owner: SourceClass


def read_annotation(tokens, i):
    j, name = i + 1, ""
    while at(tokens, j)[0] == "id":
        name = tokens[j][1]
        j += 1
        if at(tokens, j) not in (("p", "."), ("p", ":")):
            break
        j += 1
    if at(tokens, j) != ("p", "("):
        return j, (name, [])
    end = group_end(tokens, j)
    return end, (name, tokens[j + 1:end - 1])


def read_header(tokens, i):
    supers, angle, after_colon = [], 0, False
    while i < len(tokens):
        kind, value = tokens[i]
        if (kind, value) == ("p", "("):
            i = group_end(tokens, i)
            continue
        if (kind, value) == ("p", "{"):
            return i, supers, True
        if (kind == "p" and value in "}@") or (kind == "id" and value in ("fun", "val", "var", "class", "object")):
            break
        if kind == "p":
            angle += (value == "<") - (value == ">")
            after_colon = after_colon or value == ":"
        elif kind == "id" and after_colon and not angle:
            supers.append(value)
        i += 1
    return i, supers, False


def read_qualified(tokens, i):
    parts = []
    while at(tokens, i)[0] == "id":
        parts.append(tokens[i][1])
        i += 1
        if at(tokens, i) != ("p", "."):
            break
        i += 1
    return i, ".".join(parts)


def declare_class(source, tokens, i, stack, annotations, classes):
    name = tokens[i + 1][1] if at(tokens, i + 1)[0] == "id" else None
    end, supers, has_body = read_header(tokens, i + 1 + (name is not None))
    if not name:
        return end, None
    outer = next((item for item in reversed(stack) if item), None)
    fqcn = f"{outer.fqcn}${name}" if outer else f"{source.package}.{name}"
    declared = SourceClass(name, fqcn, source, supers)
    classes.append(declared)
    if outer and any(annotation == "Nested" for annotation, _ in annotations):
        outer.nested = True
    return end, declared if has_body else None


def declare_method(tokens, i, stack, annotations):
    j = i + 1
    while j < len(tokens) and tokens[j] != ("p", "("):
        j += 1
    owner = stack[-1] if stack else None
    if owner and any(annotation in TEST_ANNOTATIONS for annotation, _ in annotations):
        owner.methods.append(Method(tokens[j - 1][1], annotations, owner))
    return group_end(tokens, j)


def parse_source(text):
    source = SourceFile(tokenize(text))
    tokens, stack, classes, annotations, pending, i = source.tokens, [], [], [], None, 0
    while i < len(tokens):
        kind, value = tokens[i]
        if (kind, value) == ("p", "@"):
            i, annotation = read_annotation(tokens, i)
            annotations.append(annotation)
            continue
        if kind == "id" and value in ("package", "import") and not stack:
            i, name = read_qualified(tokens, i + 1)
            if value == "package":
                source.package = name
            else:
                source.imports.add(name)
            continue
        if kind == "id" and value in ("class", "object", "interface") and tokens[i - 1] != ("p", ":"):
            i, pending = declare_class(source, tokens, i, stack, annotations, classes)
            annotations = []
            continue
        if kind == "id" and value == "fun" and at(tokens, i + 1) != ("id", "interface"):
            i = declare_method(tokens, i, stack, annotations)
            annotations = []
            continue
        if kind == "id" and value in ("val", "var"):
            annotations = []
        elif (kind, value) == ("p", "{"):
            stack.append(pending)
            pending = None
        elif (kind, value) == ("p", "}") and stack:
            stack.pop()
        i += 1
    return classes


def count_entries(tokens, name):
    starts = [j for j in range(2, len(tokens)) if tokens[j - 2:j + 1] == [("id", "enum"), ("id", "class"), ("id", name)]]
    if len(starts) != 1:
        return None
    i, count = read_header(tokens, starts[0] + 1)[0] + 1, 0
    while at(tokens, i)[0] == "id" or at(tokens, i) == ("p", "@"):
        if at(tokens, i) == ("p", "@"):
            i = read_annotation(tokens, i)[0]
            continue
        count, i = count + 1, i + 1
        while at(tokens, i) in (("p", "("), ("p", "{")):
            i = group_end(tokens, i)
        if at(tokens, i) != ("p", ","):
            break
        i += 1
    return count or None


def read_sources(repo, commit):
    if commit:
        command = ["git", "-C", repo, "archive", "--format=tar", commit, *SOURCE_ROOTS]
        done = subprocess.run(command, capture_output=True)
        if done.returncode:
            raise InputError(done.stderr.decode("utf-8", "replace").strip())
        with tarfile.open(fileobj=io.BytesIO(done.stdout)) as tar:
            members = [m for m in tar.getmembers() if m.isfile() and m.name.endswith(".kt")]
            return {m.name: tar.extractfile(m).read().decode("utf-8") for m in members}
    files = {}
    for root in SOURCE_ROOTS:
        for folder, _, names in os.walk(os.path.join(repo, root)):
            for name in (n for n in names if n.endswith(".kt")):
                path = os.path.join(folder, name)
                with open(path, encoding="utf-8") as handle:
                    files[os.path.relpath(path, repo).replace(os.sep, "/")] = handle.read()
    return files


class Sources:
    def __init__(self, files):
        self.files = files
        self.classes = defaultdict(list)
        for path, text in sorted(files.items()):
            if path.startswith(SOURCE_ROOTS[0] + "/"):
                for declared in parse_source(text):
                    self.classes[declared.name].append(declared)

    def enum_size(self, name, user):
        pattern = re.compile(rf"\benum\s+class\s+{re.escape(name)}\b")
        found = [text for text in self.files.values() if pattern.search(text)]
        if len(found) > 1:
            found = [text for text in found if visible(text, name, user)]
        return count_entries(tokenize(found[0]), name) if len(found) == 1 else None


def visible(text, name, user):
    match = re.search(r"^package\s+([\w.]+)", text, re.M)
    package = match.group(1) if match else ""
    return package == user.package or f"{package}.{name}" in user.imports


def list_size(tokens):
    if not tokens or tokens[0] != ("p", "["):
        return None
    return len(split_top(tokens[1:-1]))


def value_count(args, method, sources):
    named, positional = arguments(args)
    return list_size(next(iter(named.values()))) if len(named) == 1 and not positional else None


def csv_count(args, method, sources):
    named, positional = arguments(args)
    if "textBlock" in named or "useHeadersInDisplayName" in named:
        return None
    if "value" in named:
        return list_size(named["value"])
    return len(positional) or None


def enum_count(args, method, sources):
    named, positional = arguments(args)
    target = named.get("value") or (positional[0] if positional else [])
    if len(target) < 4 or target[-3:] != [("p", ":"), ("p", ":"), ("id", "class")]:
        return None
    total = sources.enum_size(target[-4][1], method.owner.file)
    names = named.get("names")
    if not names:
        return total if set(named) <= {"value"} else None
    size = list_size(names) if names[0] == ("p", "[") else 1
    mode = named.get("mode", [("id", "INCLUDE")])[-1][1]
    if mode == "INCLUDE":
        return size
    return total - size if mode == "EXCLUDE" and total is not None and size is not None else None


def factory_size(tokens, name):
    head = [("id", "fun"), ("id", name), ("p", "("), ("p", ")")]
    starts = [j for j in range(len(tokens)) if tokens[j:j + 4] == head]
    if len(starts) != 1:
        return None
    i = starts[0] + 4
    while at(tokens, i) not in (("p", "="), ("p", "{"), END):
        i += 1
    if at(tokens, i) != ("p", "="):
        return None
    i += 1
    if tokens[i:i + 3] == [("id", "Stream"), ("p", "."), ("id", "of")]:
        i += 2
    elif at(tokens, i) not in (("id", "listOf"), ("id", "arrayOf"), ("id", "sequenceOf")):
        return None
    if at(tokens, i + 1) != ("p", "("):
        return None
    end = group_end(tokens, i + 1)
    after = at(tokens, end)
    if after not in (("p", "}"), ("p", "@"), END) and after[1] not in ("fun", "private", "internal", "val", "const"):
        return None
    parts = split_top(tokens[i + 2:end - 1])
    return None if any(part[0] == ("p", "*") for part in parts) else len(parts)


def method_count(args, method, sources):
    named, positional = arguments(args)
    wanted = [part[0][1] for part in positional if len(part) == 1 and part[0][0] == "str"]
    if named or len(wanted) != len(positional):
        return None
    sizes = [factory_size(method.owner.file.tokens, name) for name in (wanted or [method.name])]
    return None if None in sizes else sum(sizes)


def repeated_count(args, method):
    named, positional = arguments(args)
    value = named.get("value") or (positional[0] if positional else [])
    if len(value) != 1:
        return None
    kind, text = value[0]
    if kind == "num":
        return int(text)
    tokens = method.owner.file.tokens
    head = [("id", "const"), ("id", "val"), ("id", text), ("p", "=")]
    found = [tokens[j + 4] for j in range(len(tokens) - 4) if tokens[j:j + 4] == head]
    return int(found[0][1]) if len(found) == 1 and found[0][0] == "num" else None


COUNTERS = {"ValueSource": value_count, "CsvSource": csv_count, "EnumSource": enum_count, "MethodSource": method_count}


def invocation_count(method, sources):
    sizes = []
    for name, args in method.annotations:
        if name == "RepeatedTest":
            return repeated_count(args, method)
        if name.endswith("Source"):
            counter = COUNTERS.get(name)
            sizes.append(counter(args, method, sources) if counter else FIXED_SOURCES.get(name))
    return None if not sizes or None in sizes else sum(sizes)


def all_methods(declared, classes, seen=frozenset()):
    methods = list(declared.methods)
    for name in declared.supers:
        parents = classes.get(name, [])
        if len(parents) == 1 and name not in seen:
            methods += all_methods(parents[0], classes, seen | {declared.name})
    return methods
