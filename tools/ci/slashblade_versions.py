"""Exact public 1.20.1 Forge build IDs used by the native acceptance harnesses."""

CURSE_IDS = {"1.9.63": "8018222", "1.9.65": "8090912", "1.9.67": "9864144"}
DEFAULT_VERSION = "1.9.63"


def suite_version(suite, requested=None):
    return requested or ("1.9.65" if "slashblade1965" in suite["flags"] else DEFAULT_VERSION)
