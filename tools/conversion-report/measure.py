import json
import os
import resource
import signal
import subprocess
import sys
import time


def main():
    timeout = float(sys.argv[1])
    report = sys.argv[2]
    command = sys.argv[sys.argv.index("--") + 1:]
    start = time.monotonic()
    timed_out = False
    proc = subprocess.Popen(command, stdin=subprocess.DEVNULL, stdout=subprocess.DEVNULL,
                            stderr=subprocess.DEVNULL, start_new_session=True)
    try:
        rc = proc.wait(timeout=timeout)
    except subprocess.TimeoutExpired:
        timed_out = True
        os.killpg(proc.pid, signal.SIGKILL)
        rc = proc.wait()
    try:
        os.killpg(proc.pid, signal.SIGKILL)
    except ProcessLookupError:
        pass
    ms = int((time.monotonic() - start) * 1000)
    usage = resource.getrusage(resource.RUSAGE_CHILDREN)
    result = {
        "rc": rc,
        "timedOut": timed_out,
        "ms": ms,
        "cpuMs": int((usage.ru_utime + usage.ru_stime) * 1000),
        "rssMB": round(usage.ru_maxrss / 1024, 1),
    }
    with open(report, "w") as f:
        json.dump(result, f)


if __name__ == "__main__":
    main()
