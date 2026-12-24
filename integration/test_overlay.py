import json
import tempfile
import unittest
from pathlib import Path
import xml.etree.ElementTree as ET
from apply_overlay import apply,ROOT,NAMESPACE,PACKAGE

class OverlayTest(unittest.TestCase):
    def setUp(self):
        self.tmp=tempfile.TemporaryDirectory()
        self.root=Path(self.tmp.name)
        self.src=self.root/"source"
        self.out=self.root/"out"
        self.put("app/build.gradle",'''plugins { id 'com.android.application' }
android { namespace 'com.nexion.online'
defaultConfig { applicationId "com.nexion.online"
versionCode 106
versionName "build_1.0.1" } }''')
        self.put("app/src/main/AndroidManifest.xml",'''<manifest xmlns:android="http://schemas.android.com/apk/res/android"><application android:label="@string/app_name" android:icon="@mipmap/ic_launcher" android:roundIcon="@mipmap/ic_launcher_round"><activity android:name=".SAMP" android:exported="true"/></application></manifest>''')
        self.put("app/src/main/cpp/CMakeLists.txt","cmake_minimum_required(VERSION 3.12)")
        self.put("app/src/main/cpp/samp/sample.cpp",'const char* path="/Android/data/com.nexion.online/files/";')
        self.put("app/src/main/res/layout/activity_main.xml","<test/>")
        self.put("app/src/main/java/example/Api.java",'''package com.nexion.launcher.api;
class Api {
public static final String GAME_CACHE_ZIP = "https://example.org/cache";
public static final String LAUNCHER_UPDATE_URL = "https://example.org/update";
public static final String CLIENT_LOCK_URL = BASE_URL + "/lock.json";
}''')
        self.put("app/src/main/java/example/InstallActivity.java",'''package com.nexion.launcher.activity;
class InstallActivity {
private BaseDownloadTask createDownloadTask(String url, String path) {
updateInstallProgress("Atualizando arquivos", "cache.zip", 0, soFarBytes, totalBytes);
}
void test(){long extractedTotalBytes = extractZipWithProgress(zipFile, outputDir);}
private long extractZipWithProgress(File zipFile, File outputDir) throws Exception { return 0; }
}''')
        self.put("app/src/main/assets/music/sample.txt","fixture only")
    def tearDown(self):self.tmp.cleanup()
    def put(self,p,s):
        f=self.src/p;f.parent.mkdir(parents=True,exist_ok=True);f.write_text(s)
    def run_overlay(self,cache_url="https://example.org/authorized.zip",cache_hash="a"*64):
        return apply(self.src,self.out,cache_url,cache_hash,625029521,
                     "https://example.org/update.json","https://example.org/lock.json",None)
    def test_apply(self):
        self.run_overlay()
        build=(self.out/"app/build.gradle").read_text()
        self.assertIn('namespace '+repr(NAMESPACE),build)
        self.assertIn(f'applicationId "{PACKAGE}"',build)
        self.assertNotIn(PACKAGE,(self.src/"app/build.gradle").read_text())
        self.assertFalse((self.out/"app/src/main/assets/music").exists())
        self.assertIn("verifyRiseCache(zipFile);",(self.out/"app/src/main/java/example/InstallActivity.java").read_text())
        self.assertIn("riseRemaining(soFarBytes, totalBytes)",(self.out/"app/src/main/java/example/InstallActivity.java").read_text())
        self.assertIn("android:exported=\"false\"",(self.out/"app/src/main/AndroidManifest.xml").read_text())
        layout=ET.parse(self.out/"app/src/main/res/layout/activity_main.xml")
        ids={e.get("{http://schemas.android.com/apk/res/android}id") for e in layout.iter()}
        for expected in ("edit_text_name","button_play","launcher_loading_overlay","launcher_loading_progress","social_layout","button_discord","button_instagram","button_youtube","launcher_loading_title","launcher_loading_terms","launcher_loading_logo","progress_bar"):
            self.assertIn("@+id/"+expected,ids)
    def test_reject_mismatched_data(self):
        d=json.loads((ROOT/"client-releases.json").read_text())["releases"][0]
        with self.assertRaises(ValueError):self.run_overlay(cache_url=d["url"])
        self.assertFalse(self.out.exists())
    def test_reject_source_drift(self):
        self.put("app/src/main/java/example/InstallActivity.java","package com.nexion.launcher.activity;")
        with self.assertRaises(ValueError):self.run_overlay()
        self.assertFalse(self.out.exists())
    def test_reject_http(self):
        with self.assertRaises(ValueError):self.run_overlay(cache_url="http://example.org/archive.zip")

if __name__=="__main__":unittest.main()
