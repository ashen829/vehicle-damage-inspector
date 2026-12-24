"""Checks that the running local stack behaves the way the product relies on.

Uses only the Python standard library. Start the stack first with scripts/dev.sh up.
"""

import sys

from .common import failures
from .login import check_login
from .monitoring import check_monitoring
from .services import check_database, check_queue, check_storage

for run in (check_database, check_queue, check_storage, check_login, check_monitoring):
    run()
if failures:
    sys.exit(f"{len(failures)} failed")
print("The local stack behaves as expected")
