package com.risecity.mobile;
import android.content.Context;
import java.io.File;
final class Config {
    static final String VERSION="1.2.3", HOST="52.67.13.236";
    static final int PORT=7777;
    static final boolean INSTALL_COMPATIBLE=false; // ReSA-packed base is not a verified classic runtime cache.
    static final String BASE_URL="https://github.com/risecityrp/risecity/releases/download/data-v1.0/data_risecity.zip";
    static final String MOD_URL="https://github.com/risecityrp/risecity/releases/download/cache-v1.0/cache_risecity.zip";
    static final long BASE_BYTES=458858414L, MOD_BYTES=2045843659L, TOTAL=BASE_BYTES+MOD_BYTES;
    static final long BASE_UNPACKED=812645925L, MOD_UNPACKED=4594853696L;
    static final String BASE_HASH="608d27efa3215b1ad97c181288b6c33110202a10a45c9c11ef365a10e99af68b";
    static final String MOD_HASH="0b28eb462500c9e3e5ea3c4ce5099d6c08a415b3cdc58d07a32b58080d9b1dbc";
    static final String INSTALL_ID="data-v1.0+cache-v1.0-20261224";
    static File gameDir(Context c) {
        File dir=c.getExternalFilesDir(null);
        if(dir==null) throw new IllegalStateException("Armazenamento externo indisponível.");
        return dir;
    }
    static File work(Context c){return new File(gameDir(c),".rise_installer");}
    static File marker(Context c){return new File(gameDir(c),".rise_installed");}
    static boolean installed(Context c) {
        try { return marker(c).isFile() && new File(gameDir(c),"multiplayer/multiplayer.bin").isFile()
            && new File(gameDir(c),"data/data.bin").isFile()
            && markerMatches(c); }
        catch(Exception e){ return false;}
    }
    private static boolean markerMatches(Context c) throws java.io.IOException {
        File f=marker(c); if(f.length()>256)return false;
        try(java.io.FileInputStream in=new java.io.FileInputStream(f)){
            byte[] b=new byte[(int)f.length()]; int n=in.read(b);return n==b.length&&INSTALL_ID.equals(new String(b,java.nio.charset.StandardCharsets.UTF_8));
        }
    }
    static String bytes(long value) {
        if(value<0)return "—";
        if(value>=1073741824L)return String.format(java.util.Locale.forLanguageTag("pt-BR"),"%.2f GB",value/1073741824.0);
        if(value>=1048576L)return String.format(java.util.Locale.forLanguageTag("pt-BR"),"%.1f MB",value/1048576.0);
        if(value>=1024L)return String.format(java.util.Locale.forLanguageTag("pt-BR"),"%.0f KB",value/1024.0);
        return value+" B";
    }
}
