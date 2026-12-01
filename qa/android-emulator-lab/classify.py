import json
import re
import sys
from pathlib import Path

ANSI = re.compile(r'\x1b\[[0-9;]*m')
OUTER = re.compile(r'^\d{4}-\d\d-\d\dT\S+Z ')
INNER = re.compile(r'^\d{4}-\d\d-\d\dT\S+\+00:00 elapsed=\d+\.\d+ ')
READY = r'CP_289_COMPOSE_API35_READY(?: [A-Za-z0-9_]+=[A-Za-z0-9_.-]+)+'
EXIT = r'##\[error\]Process completed with exit code (\d+)\.'
START = 'CP295 attempt 1; host-only clean guest health'
DEADLINE = "CP295 FAIL: RuntimeError('cold boot or PM deadline expired')"


def classify(text, first_line=1):
    rows = [(i, INNER.sub('', OUTER.sub('', ANSI.sub('', s))))
            for i, s in enumerate(text.split('\n'), first_line)]
    while rows and rows[-1][1] == '':
        rows.pop()
    begins = [n for n, s in rows if s.startswith('##[group]Run ')]
    ends = [n for n, s in rows if s == '##[endgroup]']
    scope, runtime = 'UNFRAMED', []
    if rows and rows[0][1] == START and not begins and not ends:
        scope, runtime = 'CP295_RUNTIME', rows
    elif (len(begins) == len(ends) == 1 and rows
          and begins[0] == rows[0][0] < ends[0]):
        scope = 'GROUPED_STEP'
        runtime = [(n, s) for n, s in rows if n > ends[0]]
    exits = [(n, int(m.group(1))) for n, s in runtime
             if (m := re.fullmatch(EXIT, s))]
    failed = (len(exits) == 1 and exits[0][0] == rows[-1][0]
              and exits[0][1] != 0)
    ready = [n for n, s in runtime if re.fullmatch(READY, s)]
    starts = [n for n, s in runtime if s == START]
    deadlines = [n for n, s in runtime if s == DEADLINE]
    bounded = (len(starts) == len(deadlines) == 1
               and starts[0] < deadlines[0])
    interval = [(n, s) for n, s in runtime
                if bounded and starts[0] < n < deadlines[0]]
    props = [n for n, s in interval if re.match(r'^boot-\d+-prop ', s)]
    pm = [n for n, s in interval if re.match(r'^boot-\d+-pm ', s)]
    later = [n for n, s in interval if re.match(
        r'^(?:guest-admission-devices|sample-\d+[^ ]*) ', s)]
    kind, reason = 'INSUFFICIENT_EVIDENCE', 'no bounded nonzero exit'
    if failed:
        kind, reason = 'UNCLASSIFIED_FAILURE', 'nonzero exit; cause not classified'
        if len(ready) == 1 and ready[0] < exits[0][0]:
            kind, reason = 'READY_WITH_FAILURE', 'READY followed by nonzero exit'
        elif (not ready and bounded and deadlines[0] < exits[0][0]
              and props and not pm and not later):
            kind, reason = ('PRE_PM_FAILURE',
                            'boot/PM deadline; no PM call in recorded loop')
    return dict(classification=kind, reason=reason, scope=scope,
                failure_observed=bool(failed), exit=exits, ready=ready,
                deadline=deadlines,
                boot_prop_attempts=len(props) if bounded else None,
                boot_pm_attempts=len(pm) if bounded else None,
                later_gate_attempts=len(later) if bounded else None,
                readiness_proven=False, guest_qualified=False,
                execution_authorized=False, admission_status='NOT_ADMITTED')


if __name__ == '__main__':
    data = Path(sys.argv[1]).read_text(encoding='utf-8')
    print(json.dumps(classify(data, int(sys.argv[2])), sort_keys=True))
