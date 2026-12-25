"""Checks that the running local stack behaves the way the product relies on.

Uses only the Python standard library. Start the stack first with scripts/dev.sh up.
"""

import os
import sys

from .apps import check_apps
from .common import failures
from .login import check_login
from .monitoring import check_monitoring
from .services import check_database, check_queue, check_storage, check_tables

for run in (check_database, check_queue, check_storage, check_login, check_monitoring):
    run()
if "apps" in os.environ.get("COMPOSE_PROFILES", ""):
    check_tables()
    check_apps()
if failures:
    sys.exit(f"{len(failures)} failed")
print("The local stack behaves as expected")
