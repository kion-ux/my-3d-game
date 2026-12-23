#!/usr/bin/env python3
"""javac の代わり。常駐コンパイラ(javacd/JavacServer.java)に頼み、無ければ起動する。だめなら普通の javac を使う。
usage: javac.py <javacと同じ引数…>   NK_JAVACD=0 で常駐を使わない
"""
import fcntl, os, socket, struct, subprocess, sys, time

HERE = os.path.dirname(os.path.abspath(__file__))
LOCKS = os.environ.get('NK_LOCKS') or os.path.join(os.environ.get('TMPDIR', '/tmp'), 'ninkai-locks')
SRC = os.path.join(HERE, 'javacd', 'JavacServer.java')
JAVA = os.path.join(os.environ['JAVA_HOME'], 'bin', 'java') if os.environ.get('JAVA_HOME') else 'java'
SOCK = os.path.join(LOCKS, 'javacd.sock')


def connect():
    s = socket.socket(socket.AF_UNIX)
    try:
        s.connect(SOCK)
        return s
    except OSError:
        s.close()


def start():
    os.makedirs(LOCKS, exist_ok=True)
    with open(os.path.join(LOCKS, 'javacd.lock'), 'w') as lock:
        fcntl.flock(lock, fcntl.LOCK_EX)
        s = connect()
        if s:
            return s
        env = {k: v for k, v in os.environ.items() if k not in ('JAVA_TOOL_OPTIONS', '_JAVA_OPTIONS')}
        with open(os.path.join(LOCKS, 'javacd.log'), 'ab') as log:
            subprocess.Popen([JAVA, '-Xms400m', '-Xmx1900m', '-XX:+UseParallelGC', '-XX:ParallelGCThreads=2', '-XX:CICompilerCount=3', SRC, SOCK],
                             stdin=subprocess.DEVNULL, stdout=log, stderr=log, env=env, cwd='/', start_new_session=True, close_fds=True)
        for _ in range(200):
            time.sleep(0.1)
            s = connect()
            if s:
                return s


def ask(s, args):
    m = struct.pack('>i', len(args)) + b''.join(struct.pack('>i', len(b)) + b for b in (a.encode() for a in args))
    s.sendall(m)
    f = s.makefile('rb')
    h = f.read(8)
    if len(h) < 8:
        return None
    code, n = struct.unpack('>ii', h)
    return code, f.read(n)


args = [os.path.abspath(a) if a.endswith('.java') else '@' + os.path.abspath(a[1:]) if a.startswith('@') else a for a in sys.argv[1:]]
r = None
if os.environ.get('NK_JAVACD') != '0':
    s = connect() or start()
    if s:
        try:
            r = ask(s, args)
        except OSError:
            r = None
if r and r[0] != 99:
    sys.stdout.buffer.write(r[1])
    sys.exit(r[0])
sys.exit(subprocess.call([os.path.join(os.path.dirname(JAVA), 'javac') if os.path.dirname(JAVA) else 'javac', *args], stderr=subprocess.STDOUT))
