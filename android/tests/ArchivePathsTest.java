package com.risecity.mobile;
import java.io.*;
import java.nio.charset.StandardCharsets;
public final class ArchivePathsTest {
    private static int count;
    private static void eq(String expected,String actual){
        count++;if(expected==null?actual!=null:!expected.equals(actual))throw new AssertionError("Expected "+expected+", got "+actual);
    }
    private static void rejects(String path,boolean mod) throws Exception {
        count++;try{ArchivePaths.map(path,mod);throw new AssertionError("Accepted unsafe "+path);}catch(IOException expected){}
    }
    public static void main(String[] argv)throws Exception{
        eq("models/game.img",ArchivePaths.map("files/models/game.img",false));
        eq(null,ArchivePaths.map("files/logcat/flutter.log",false));
        eq(null,ArchivePaths.map("files/",false));
        eq("data/maps/LA/map.ipl",ArchivePaths.map("files/FM Mods 1.4/data/ro.alyn_sampmobile.game/files/data/maps/LA/map.ipl",true));
        eq("_legacy_mod/media/monetloader/LineHudMobile.lua",ArchivePaths.map("files/FM Mods 1.4/media/ro.alyn_sampmobile.game/monetloader/LineHudMobile.lua",true));
        eq("_legacy_mod/cleo/sa/sample.csi",ArchivePaths.map("files/FM Mods 1.4/cleo/sa/sample.csi",true));
        rejects("files/../anything",false);rejects("/files/data.bin",false);
        rejects("files/..\\anything",false);rejects("files/.rise_installed",false);
        rejects("something/not-expected.bin",true);
        if(argv.length==2){
            for(int i=0;i<2;i++){
                int valid=0,skipped=0;
                try(BufferedReader in=new BufferedReader(new InputStreamReader(new FileInputStream(argv[i]),StandardCharsets.UTF_8))){
                    String path;while((path=in.readLine())!=null){String mapped=ArchivePaths.map(path,i==1);if(mapped==null)skipped++;else valid++;}
                }
                System.out.println((i==0?"Base":"Cache")+": "+valid+" mapped, "+skipped+" skipped");
            }
        }
        System.out.println("Archive mapping tests passed: "+count);
    }
}
