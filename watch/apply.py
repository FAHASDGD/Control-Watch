"""Install into a dedicated copy of the pinned upstream checkout."""
import subprocess
import sys
from pathlib import Path

REVISION = "582fc5376a4750e1c240f0ac9a189680525b3f45"
root = Path(sys.argv[1]).resolve()


def git(*args):
    return subprocess.check_output(["git", *args], cwd=root)


if git("rev-parse", "HEAD").decode().strip() != REVISION:
    sys.exit("Unsupported firmware revision")

changes = {}
for name in ("focus.h", "day_focus.h", "day_focus.c"):
    changes[root / "app/src" / name] = (None, Path(__file__).with_name(name).read_bytes())


def hook(path, include, anchor, insertion):
    original = git("show", "HEAD:" + path)
    code = original.decode()
    if code.count(include) != 1 or code.count(anchor) != 1:
        sys.exit(f"Unexpected upstream source: {path}")
    code = code.replace(include, include + '\n#include "day_focus.h"')
    code = code.replace(anchor, insertion + anchor)
    changes[root / path] = (original, code.encode())


hook("app/src/sm/smf_display.c", '#include "hpi_dfu.h"',
     '        hpi_disp_push_subjects();',
     '''        day_focus_display(!s_display_asleep && !s_sleep_is_aod,
                          curr_screen == SCR_HOME && !toast_timer && !hpi_dfu_is_active());
''')
hook("app/src/ui/hpi_ui_subjects.c", '#include "hpi_sys.h"',
     '    lv_subject_copy_string(&subj_date, b);',
     '    day_focus_format(b, sizeof(b));\n')

# Preflight every target before touching any file.
for path, (before, after) in changes.items():
    if (path.read_bytes() if path.exists() else None) not in (before, after):
        sys.exit(f"Refusing to overwrite local changes: {path}")
for path, (_, after) in changes.items():
    if not path.exists() or path.read_bytes() != after:
        path.write_bytes(after)
