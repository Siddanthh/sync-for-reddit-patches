"""Run from the root with JDK 21. Only checksum-pinned Maven dependencies use the network."""
from hashlib import sha256
from pathlib import Path
import os
import subprocess
import tempfile
import urllib.request

deps = {
    "com/squareup/okhttp3/okhttp-jvm/5.3.2/okhttp-jvm-5.3.2": "c771f48075b763f6c322055e21129a94b7de4c1faf3f8f58ace320b0c9517a30",
    "com/squareup/okio/okio-jvm/3.16.4/okio-jvm-3.16.4": "2196b993cd34dbbd919e7e01f57a4781b58bee80f86106163e287c20343a96a7",
    "org/jetbrains/kotlin/kotlin-stdlib/2.2.21/kotlin-stdlib-2.2.21": "6558a3d233da56a20934b32159f9db5f86ed5816ef098f78a2c223dc6abb79dd",
    "org/json/json/20250517/json-20250517": "3ea61b2a06e31edf1c91134fe9106b0ebb16628be169f3db75bc7a2b06b45796",
}
jars = Path("build/http-jars")
jars.mkdir(parents=True, exist_ok=True)
classpath = []
for dep, digest in deps.items():
    jar = jars / (dep.split("/")[-1] + ".jar")
    if not jar.exists():
        with urllib.request.urlopen("https://repo.maven.apache.org/maven2/" + dep + ".jar", timeout=30) as response:
            jar.write_bytes(response.read())
    if sha256(jar.read_bytes()).hexdigest() != digest:
        raise ValueError("Unexpected dependency checksum for " + dep)
    classpath.append(str(jar))

with tempfile.TemporaryDirectory() as tmp:
    for fixture in sorted(Path(__file__).parent.glob("*Test.java")):
        text = fixture.read_text(encoding="utf-8")
        for line in text.splitlines():
            if line.startswith("// include "):
                name, start, stop = line[11:].split("|")
                path, = Path("extensions").glob(name + ".java") if "/" in name else Path("extensions").rglob(name + ".java")
                source = path.read_text(encoding="utf-8")
                first = source.index(start)
                last = source.index(stop, first) if stop else source.rindex("}")
                text = text.replace(line, source[first:last])
        target = Path(tmp) / fixture.name
        target.write_text(text, encoding="utf-8")
        subprocess.run(["java", "-ea", "-cp", os.pathsep.join(classpath), str(target)], check=True)
