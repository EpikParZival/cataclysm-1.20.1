#!/usr/bin/env python3
"""Run the Starfall geometry probe against the current renderer on Loom's mapped client classpath."""
import os
from pathlib import Path
import shlex
import subprocess
import tempfile

here = Path(__file__).resolve().parent
repo = here.parents[2]
args = repo / 'build/loom-cache/argFiles/runClient'
if not args.is_file():
    raise SystemExit('Run the Loom runClient configuration once to generate its mapped classpath.')
tokens = shlex.split(args.read_text())
cp = tokens[tokens.index('-classpath') + 1]
java_home = os.environ.get('JAVA_HOME')
java = str(Path(java_home) / 'bin/java') if java_home else 'java'
javac = str(Path(java_home) / 'bin/javac') if java_home else 'javac'
renderer = repo / 'src/main/java/parzival/cataclysm/character/build/power/illagerrts/client/CaptainBlastDust.java'
with tempfile.TemporaryDirectory(prefix='starfall-dust-probe-') as output:
    subprocess.run([javac, '-proc:none', '-classpath', cp, '-d', output, str(renderer),
                    str(here / 'StarfallDustProjectionProbe.java')], cwd=repo, check=True)
    subprocess.run([java, '-classpath', output + os.pathsep + cp, 'StarfallDustProjectionProbe'],
                   cwd=repo, check=True)
