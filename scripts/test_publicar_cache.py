from pathlib import Path
import subprocess
import tempfile
import unittest
from unittest.mock import patch

import publicar_cache as publisher


class PublicarCacheTest(unittest.TestCase):
    def setUp(self):
        temp = tempfile.TemporaryDirectory()
        self.addCleanup(temp.cleanup)
        self.source = Path(temp.name) / "ped.ifp"
        self.source.write_bytes(b"simulated IFP")
        old = {"path": "anim/ped.ifp", "size": 10, "sha256": "old"}
        self.part = {"id": "anim-ped", "type": "file", "size": 10, "sha256": "old", "files": [old],
                     "url": f"https://github.com/{publisher.REPO}/releases/download/cache-anim-ped/ped.ifp"}
        self.size, self.digest = publisher.validate_file(self.source, self.part)
        self.old = {"id": 1, "size": 10, "digest": "sha256:old"}
        self.new = {"id": 2, "size": self.size, "digest": f"sha256:{self.digest}"}

    def test_dry_run_does_not_dispatch_or_replace(self):
        with (patch.object(publisher, "manifest", return_value={"anim-ped": self.part}),
              patch.object(publisher, "assets", return_value={"ped.ifp": self.old}),
              patch.object(publisher, "promote") as promote, patch.object(publisher, "gh") as gh):
            publisher.publish("anim-ped", self.source, dry_run=True)
        promote.assert_not_called()
        gh.assert_not_called()

    def test_dispatch_follows_promotion_and_backup_waits_for_manifest(self):
        calls = []
        with (patch.object(publisher, "manifest", return_value={"anim-ped": self.part}),
              patch.object(publisher, "assets", side_effect=[{"ped.ifp": self.old}, {"backup": self.old}]),
              patch.object(publisher, "promote", side_effect=lambda *args: calls.append("promote") or "backup"),
              patch.object(publisher, "gh", side_effect=lambda *args: calls.append(args[0:2])),
              patch.object(publisher, "wait_for_manifest", side_effect=lambda *args: calls.append("confirm"))):
            publisher.publish("anim-ped", self.source, dry_run=False)
        self.assertEqual(calls, ["promote", ("workflow", "run"), "confirm", ("api", "--method")])

    def test_existing_upload_dispatches_when_manifest_lags(self):
        with (patch.object(publisher, "manifest", return_value={"anim-ped": self.part}),
              patch.object(publisher, "assets", return_value={"ped.ifp": self.new}),
              patch.object(publisher, "promote") as promote, patch.object(publisher, "gh") as gh,
              patch.object(publisher, "wait_for_manifest") as wait):
            publisher.publish("anim-ped", self.source, dry_run=False)
        promote.assert_not_called()
        gh.assert_called_once_with("workflow", "run", publisher.WORKFLOW, "--repo", publisher.REPO, "--ref", "main")
        wait.assert_called_once_with("anim-ped", self.size, self.digest)

    def test_failed_promotion_restores_active_asset(self):
        current = {"ped.ifp": self.old}

        def stage(*args):
            self.assertEqual(args[:3], ("release", "upload", "cache-anim-ped"))
            upload = Path(args[3])
            self.assertEqual(upload.read_bytes(), self.source.read_bytes())
            current[upload.name] = self.new

        def rename(id_, name):
            if id_ == self.new["id"]:
                raise subprocess.CalledProcessError(1, "rename")
            previous = next(key for key, value in current.items() if value["id"] == id_)
            current[name] = current.pop(previous)

        with (patch.object(publisher, "assets", side_effect=lambda _tag: current.copy()),
              patch.object(publisher, "gh", side_effect=stage), patch.object(publisher, "rename", side_effect=rename)):
            with self.assertRaisesRegex(RuntimeError, "Falha ao publicar"):
                publisher.promote(self.source, "cache-anim-ped", "ped.ifp", self.old, self.size, self.digest)
        self.assertEqual(current["ped.ifp"], self.old)
        self.assertIn(self.new, current.values())

    def test_confirmation_requires_the_file_entry_to_match(self):
        part = dict(self.part, size=self.size, sha256=self.digest)
        self.assertFalse(publisher.manifest_matches(part, self.size, self.digest))
        part["files"] = [{"size": self.size, "sha256": self.digest}]
        self.assertTrue(publisher.manifest_matches(part, self.size, self.digest))


if __name__ == "__main__":
    unittest.main()
