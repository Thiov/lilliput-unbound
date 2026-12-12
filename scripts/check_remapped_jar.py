#!/usr/bin/env python3
"""Checks a remapped (intermediary) Fabric jar for mixin methods that kept a Mojang name.

On obfuscated targets (1.21.x Fabric) tiny-remapper renames a mixin's annotated members and every method that
overrides one of the mixin class's own supertypes. A plain method meant to override a method of the mixin's
*target* (a default getter added to ServerLevel, say) is not renamed unless the mixin class itself declares the
interface or superclass it overrides; in the game it is then a new method nobody calls (D418). This lists every
method of a mixin class whose name is neither one of ours (gb$..., lambdas, Mixin's handlers) nor an
intermediary name (method_...), which is exactly that case.

    scripts/check_remapped_jar.py path/to/mod.jar
Exit status 1 when such a method exists.
"""
import struct
import sys
import zipfile

OURS = ("gb$", "lambda$", "method_", "handler$", "redirect$", "modify$", "localvar$", "<init>", "<clinit>")


def method_names(data):
    """Names of the methods declared in a class file."""
    pos = 8
    (count,) = struct.unpack_from(">H", data, pos)
    pos += 2
    utf8 = {}
    i = 1
    while i < count:
        tag = data[pos]
        if tag == 1:
            (n,) = struct.unpack_from(">H", data, pos + 1)
            utf8[i] = data[pos + 3:pos + 3 + n].decode("utf-8", "replace")
            pos += 3 + n
        elif tag in (3, 4):
            pos += 5
        elif tag in (5, 6):
            pos += 9
            i += 1
        elif tag in (7, 8, 16, 19, 20):
            pos += 3
        elif tag in (9, 10, 11, 12, 17, 18):
            pos += 5
        elif tag == 15:
            pos += 4
        else:
            raise ValueError("unknown constant pool tag %d" % tag)
        i += 1
    pos += 6  # access, this, super
    (interfaces,) = struct.unpack_from(">H", data, pos)
    pos += 2 + 2 * interfaces

    def skip_members(p):
        (n,) = struct.unpack_from(">H", data, p)
        p += 2
        names = []
        for _ in range(n):
            _, name, _, attrs = struct.unpack_from(">HHHH", data, p)
            p += 8
            names.append(utf8.get(name, "?"))
            for _ in range(attrs):
                (length,) = struct.unpack_from(">I", data, p + 2)
                p += 6 + length
        return p, names

    pos, _ = skip_members(pos)  # fields
    _, methods = skip_members(pos)
    return methods


def main():
    if len(sys.argv) != 2:
        print(__doc__)
        return 2
    bad = []
    with zipfile.ZipFile(sys.argv[1]) as jar:
        for entry in jar.namelist():
            if not entry.startswith("gulliverblocks/mixin/") or not entry.endswith(".class"):
                continue
            for name in method_names(jar.read(entry)):
                if not name.startswith(OURS):
                    bad.append("%s: %s" % (entry[:-6].replace("/", "."), name))
    for b in bad:
        print("  mixin method kept its Mojang name (not remapped): " + b)
    print("checked the mixins of %s: %d unremapped" % (sys.argv[1].rsplit("/", 1)[-1], len(bad)))
    return 1 if bad else 0


if __name__ == "__main__":
    sys.exit(main())
