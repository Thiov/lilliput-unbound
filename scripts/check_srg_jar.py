#!/usr/bin/env python3
"""Checks a reobfuscated Forge 1.20.1 jar (SRG names) for mixins that would do nothing, or crash, in the game.

ForgeGradle-style reobfuscation renames a mixin's shadows and the methods that override one of the mixin class's own
supertypes; annotation strings are translated at run time through the refmap the annotation processor wrote. So, as
scripts/check_remapped_jar.py does for Fabric's intermediary jars (D418), this lists:

  - every method of a mixin class whose name is neither one of ours (gb$..., lambdas, Mixin's handlers) nor an SRG name
    (m_123_): a method meant to override one of the target's that kept its Mojang name is dead in the game;
  - every @Shadow field or method that kept its Mojang name (unless it says remap = false);
  - every injector method, @At target, @Accessor and @Invoker without an entry in the refmap (unless remap = false; a
    constructor alone and a target outside Minecraft need none).

    scripts/check_srg_jar.py path/to/mod.jar
Exit status 1 when something is listed.
"""
import json
import re
import struct
import sys
import zipfile

OURS = ("gb$", "lambda$", "m_", "handler$", "redirect$", "modify$", "localvar$", "<init>", "<clinit>", "access$")
SIZES = {3: 4, 4: 4, 5: 8, 6: 8, 7: 2, 8: 2, 9: 4, 10: 4, 11: 4, 12: 4, 15: 3, 16: 2, 17: 4, 18: 4, 19: 2, 20: 2}
MIXIN = "Lorg/spongepowered/asm/mixin/"


class Reader:
    def __init__(self, data):
        self.d, self.p = data, 0

    def u1(self):
        self.p += 1
        return self.d[self.p - 1]

    def u2(self):
        self.p += 2
        return struct.unpack_from(">H", self.d, self.p - 2)[0]

    def u4(self):
        self.p += 4
        return struct.unpack_from(">I", self.d, self.p - 4)[0]


def parse(data):
    """((fields, methods), data, the @Mixin's values) of a class file; members as (name, descriptor, annotations)."""
    r = Reader(data)
    r.p = 8
    pool, i, n = {}, 1, r.u2()
    while i < n:
        tag = r.u1()
        if tag == 1:
            size = r.u2()
            pool[i] = r.d[r.p:r.p + size].decode("utf-8", "replace")
            r.p += size
        else:
            r.p += SIZES[tag]
            i += tag in (5, 6)
        i += 1

    def value():
        tag = chr(r.u1())
        if tag == "e":
            r.u2()
            return pool[r.u2()]
        if tag == "@":
            return annotation()
        if tag == "[":
            return [value() for _ in range(r.u2())]
        index = r.u2()
        return pool.get(index) if tag == "s" else ("Z", index) if tag == "Z" else None

    def annotation():
        kind = pool[r.u2()]
        return kind, {pool[r.u2()]: value() for _ in range(r.u2())}

    r.p += 6
    interfaces = r.u2()
    r.p += 2 * interfaces
    out = []
    for _ in range(2):
        members = []
        for _ in range(r.u2()):
            r.u2()
            name, desc, notes = pool[r.u2()], pool[r.u2()], []
            for _ in range(r.u2()):
                attr, size = pool[r.u2()], r.u4()
                end = r.p + size
                if attr in ("RuntimeVisibleAnnotations", "RuntimeInvisibleAnnotations"):
                    notes += [annotation() for _ in range(r.u2())]
                r.p = end
            members.append((name, desc, notes))
        out.append(members)
    own = {}
    for _ in range(r.u2()):
        attr, size = pool[r.u2()], r.u4()
        end = r.p + size
        if attr in ("RuntimeVisibleAnnotations", "RuntimeInvisibleAnnotations"):
            own.update({k: v for k, v in (annotation() for _ in range(r.u2()))})
        r.p = end
    return out, data, own.get(MIXIN + "Mixin;", {})


def off(data, values, outer=False):
    """Whether an annotation says remap = false (a boolean is an index of an Integer constant), or the one around it does."""
    v = values.get("remap")
    if not isinstance(v, tuple):
        return outer
    r = Reader(data)
    r.p = 8
    i, n = 1, r.u2()
    while i < n:
        tag = r.u1()
        if tag == 3 and i == v[1]:
            return r.u4() == 0
        size = r.u2() if tag == 1 else SIZES[tag]
        r.p += size
        i += 1 + (tag in (5, 6))
    return False


def ats(v):
    if isinstance(v, tuple) and isinstance(v[0], str) and v[0].endswith("/At;"):
        yield v[1]
    elif isinstance(v, tuple) and len(v) == 2 and isinstance(v[1], dict):
        for x in v[1].values():
            yield from ats(x)
    elif isinstance(v, list):
        for x in v:
            yield from ats(x)


def main():
    if len(sys.argv) != 2:
        print(__doc__)
        return 2
    bad, checked = [], 0
    with zipfile.ZipFile(sys.argv[1]) as jar:
        config = json.loads(jar.read("lilliput_unbound.mixins.json"))
        if "refmap" not in config or config["refmap"] not in jar.namelist():
            print("  the mixin config names no refmap that is in the jar")
            return 1
        refmap = json.loads(jar.read(config["refmap"]))["mappings"]
        if "MixinConfigs" not in jar.read("META-INF/MANIFEST.MF").decode():
            bad.append("META-INF/MANIFEST.MF names no MixinConfigs")
        for name in config["mixins"] + config["client"]:
            path = (config["package"] + "." + name).replace(".", "/")
            (fields, methods), data, mixin = parse(jar.read(path + ".class"))
            known = refmap.get(path, {})
            plain = off(data, mixin)  # a mixin into the loader's own class

            def need(key, what):
                nonlocal checked
                checked += 1
                if key not in known:
                    bad.append("%s: %s has no refmap entry: %s" % (name, what, key))

            for kind, members, srg in (("field", fields, r"f_\d+_"), ("method", methods, r"m_\d+_")):
                for member, desc, notes in members:
                    shadow = [v for k, v in notes if k == MIXIN + "Shadow;"]
                    if shadow and not re.fullmatch(srg, member) and not off(data, shadow[0], plain):
                        bad.append("%s: @Shadow %s kept its Mojang name: %s" % (name, kind, member))
                    elif kind == "method" and not shadow and not member.startswith(OURS):
                        bad.append("%s: method kept its Mojang name: %s" % (name, member))
                    for k, v in notes:
                        if not k.startswith(MIXIN) or k.endswith(("/Shadow;", "/Unique;", "/Final;", "/Mutable;", "/Overwrite;")) or off(data, v, plain):
                            if not any(True for _ in ats((k, v))) or not k.startswith(MIXIN):
                                continue
                        if k.endswith(("gen/Accessor;", "gen/Invoker;")):
                            if not v.get("value", "").startswith("<init>"):
                                need(v.get("value") or member, k.split("/")[-1][:-1])
                            continue
                        if not off(data, v, plain):
                            for target in v.get("method") or []:
                                if not target.startswith(("<init>", "<clinit>", "lambda$")) or "net/minecraft/" in target:
                                    if target not in ("<init>", "<clinit>"):
                                        need(target, "injected method")
                        for at in ats((k, v)):
                            target = at.get("target")
                            if target and "net/minecraft/" in target.split("(")[0].split(":")[0] and "<init>" not in target and not off(data, at, off(data, v, plain)):
                                need(target, "@At target")
    for b in bad:
        print("  " + b)
    print("checked %d refmap references of %s: %d problems" % (checked, sys.argv[1].rsplit("/", 1)[-1], len(bad)))
    return 1 if bad else 0


if __name__ == "__main__":
    sys.exit(main())
