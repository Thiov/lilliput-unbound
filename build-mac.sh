#!/usr/bin/env bash
# Mac build for gulliver-blocks — same approach as gulliver-fabric's build-mac.sh:
# resolves the JDK and libraries from the local PrismLauncher install + Gradle
# caches and generates the all-public MC jar on the fly via ASM.
set -e
cd "$(dirname "$0")"

VERSION="1.0.0-fabric"
MODID="gulliverblocks"

PRISM="$HOME/Library/Application Support/PrismLauncher"
JDK="$HOME/.gradle/jdks/eclipse_adoptium-25-aarch64-os_x.2/jdk-25.0.3+9/Contents/Home"
ASM="$PRISM/libraries/org/ow2/asm/asm/9.10.1/asm-9.10.1.jar"
MC_RAW="$PRISM/libraries/com/mojang/minecraft/26.1.2/minecraft-26.1.2-client.jar"
LOADER="$PRISM/libraries/net/fabricmc/fabric-loader/0.19.3/fabric-loader-0.19.3.jar"
MIXIN="$PRISM/libraries/net/fabricmc/sponge-mixin/0.17.3+mixin.0.8.7/sponge-mixin-0.17.3+mixin.0.8.7.jar"
GSON="$(find "$HOME/.gradle/caches" -name 'gson-2.13.2.jar' ! -name '*sources*' | head -1)"
FABRIC_API="$PRISM/instances/gulliver-26.1.2/minecraft/mods/fabric-api-0.154.0+26.1.2.jar"

WORK="build/mac"
rm -rf "$WORK"; mkdir -p "$WORK/classes" "$WORK/jar" build/libs "$WORK/fapi"

# 1) all-public MC jar (reuse gulliver's if present, else regenerate)
GULLIVER_ALLPUB="../gulliver-fabric-main/build/mac/mc-allpublic.jar"
if [ -f "$GULLIVER_ALLPUB" ]; then
  cp "$GULLIVER_ALLPUB" "$WORK/mc-allpublic.jar"
else
  cat > "$WORK/AllPublic.java" <<'JAVA'
import org.objectweb.asm.*; import java.io.*; import java.util.jar.*;
public class AllPublic {
  static int pub(int a){return (a & ~(Opcodes.ACC_PRIVATE|Opcodes.ACC_PROTECTED))|Opcodes.ACC_PUBLIC;}
  public static void main(String[] a) throws Exception {
    try(JarFile in=new JarFile(a[0]); JarOutputStream o=new JarOutputStream(new BufferedOutputStream(new FileOutputStream(a[1])))){
      var es=in.entries();
      while(es.hasMoreElements()){ JarEntry e=es.nextElement(); byte[] d=in.getInputStream(e).readAllBytes();
        if(e.getName().endsWith(".class")){ ClassReader cr=new ClassReader(d); ClassWriter cw=new ClassWriter(cr,0);
          cr.accept(new ClassVisitor(Opcodes.ASM9,cw){
            public void visit(int v,int ac,String n,String s,String sp,String[] i){super.visit(v,pub(ac),n,s,sp,i);}
            public void visitInnerClass(String n,String ou,String ir,int ac){super.visitInnerClass(n,ou,ir,pub(ac));}
            public FieldVisitor visitField(int ac,String n,String de,String s,Object vv){return super.visitField(pub(ac),n,de,s,vv);}
            public MethodVisitor visitMethod(int ac,String n,String de,String s,String[] ex){return super.visitMethod(pub(ac),n,de,s,ex);}
          },0); d=cw.toByteArray(); }
        o.putNextEntry(new JarEntry(e.getName())); o.write(d); o.closeEntry(); } } } }
JAVA
  "$JDK/bin/javac" -cp "$ASM" -d "$WORK" "$WORK/AllPublic.java"
  "$JDK/bin/java" -cp "$WORK:$ASM" AllPublic "$MC_RAW" "$WORK/mc-allpublic.jar"
fi

# 2) fabric-api nested modules
( cd "$WORK/fapi" && "$JDK/bin/jar" xf "$FABRIC_API" META-INF/jars )

# 3) classpath (gson pinned first; skip minecraft/gson dupes from prism libs)
CP="$GSON:$WORK/mc-allpublic.jar:$LOADER:$MIXIN"
for j in "$WORK/fapi/META-INF/jars/"*.jar; do CP="$CP:$j"; done
while IFS= read -r j; do CP="$CP:$j"; done < <(find "$PRISM/libraries" -name '*.jar' ! -path '*minecraft*' ! -path '*gson*')

# 3b) optional: compile against gulliver for the soft-compat module
GULLIVER_JAR="../gulliver-fabric-main/build/libs/gulliver-0.14.3-fabric.jar"
if [ -f "$GULLIVER_JAR" ]; then CP="$CP:$GULLIVER_JAR"; fi

# 4) compile + jar
find src/main/java -name '*.java' > "$WORK/sources.txt"
echo "Compiling $(wc -l < "$WORK/sources.txt" | tr -d ' ') sources..."
"$JDK/bin/javac" --release 25 -encoding UTF-8 -cp "$CP" -d "$WORK/classes" -Xlint:none @"$WORK/sources.txt"
cp -r "$WORK/classes/." "$WORK/jar/"
cp -r src/main/resources/. "$WORK/jar/"
python3 - "$WORK/jar/fabric.mod.json" "$VERSION" <<'PY'
import sys
p, v = sys.argv[1], sys.argv[2]
s = open(p).read().replace("${version}", v)   # read FULLY before truncating
open(p, "w").write(s)
PY
( cd "$WORK/jar" && "$JDK/bin/jar" cf "../../libs/${MODID}-${VERSION}.jar" . )
echo "Built build/libs/${MODID}-${VERSION}.jar"
