import sys
from pathlib import Path
import unittest

sys.path.insert(0, str(Path(__file__).resolve().parents[1] / "context-audit"))
from open_trace import parse_opens


class ContextTraceTest(unittest.TestCase):
    def test_successful_open_is_not_a_command_mention(self):
        events = [
            '123 openat(AT_FDCWD, "docs/read.md", O_RDONLY|O_CLOEXEC) = 3</work/docs/read.md>',
            '123 openat(AT_FDCWD, "missing.md", O_RDONLY) = -1 ENOENT (No such file or directory)',
            '123 openat(AT_FDCWD, "new.md", O_WRONLY|O_CREAT, 0666) = 4</work/new.md>',
            '123 openat(AT_FDCWD, "/etc/hosts", O_RDONLY) = 5</etc/hosts>',
            '123 openat(AT_FDCWD, "/work2/not-this-repo.md", O_RDONLY) = 6</work2/not-this-repo.md>',
        ]
        self.assertEqual(["docs/read.md"], parse_opens(events, "/work"))

    def test_unfinished_and_resumed_syscalls(self):
        events = [
            '12 openat(AT_FDCWD, "docs/a.md", O_RDONLY <unfinished ...>',
            '13 openat(AT_FDCWD, "docs/b.md", O_RDONLY) = 4</work/docs/b.md>',
            '12 <... openat resumed>) = 3</work/docs/a.md>',
        ]
        self.assertEqual(["docs/a.md", "docs/b.md"], parse_opens(events, "/work"))

    def test_missing_fd_annotation_or_truncated_trace_fails_closed(self):
        for events in [
            ['12 openat(AT_FDCWD, "docs/a.md", O_RDONLY) = 3'],
            ['12 openat(AT_FDCWD, "docs/a.md", O_RDONLY <unfinished ...>'],
            ['strace: Process 12 detached'],
        ]:
            with self.assertRaises(ValueError):
                parse_opens(events, "/work")


if __name__ == "__main__":
    unittest.main()
