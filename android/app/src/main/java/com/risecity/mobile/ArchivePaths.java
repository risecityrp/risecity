package com.risecity.mobile;
import java.io.IOException;
final class ArchivePaths {
    private static final String MOD_ROOT="files/FM Mods 1.4/";
    private static final String MOD_DATA=MOD_ROOT+"data/ro.alyn_sampmobile.game/files/";
    private static final String MOD_MEDIA=MOD_ROOT+"media/ro.alyn_sampmobile.game/";
    private static final String MOD_CLEO=MOD_ROOT+"cleo/";
    static String map(String input,boolean mod) throws IOException {
        if (input==null || input.isEmpty()) return null;
        if(input.indexOf('\\')>=0 || input.charAt(0)=='/' || input.indexOf('\0')>=0 || input.indexOf(':')>=0)throw new IOException("Caminho inválido no ZIP.");
        for(String s:input.split("/",-1)) if(s.equals("..")||s.equals("."))throw new IOException("Caminho inseguro no ZIP.");
        String out;
        if(!mod){
            if(input.equals("files/"))return null;
            if(!input.startsWith("files/"))throw new IOException("Estrutura da data diferente da esperada.");
            out=input.substring(6);
            if(out.equals("logcat")||out.startsWith("logcat/"))return null;
        }else{
            if(input.startsWith(MOD_DATA))out=input.substring(MOD_DATA.length());
            else if(input.startsWith(MOD_MEDIA))out="_legacy_mod/media/"+input.substring(MOD_MEDIA.length());
            else if(input.startsWith(MOD_CLEO))out="_legacy_mod/cleo/"+input.substring(MOD_CLEO.length());
            else if(input.endsWith("/")&&(MOD_DATA.startsWith(input)||MOD_MEDIA.startsWith(input)||MOD_CLEO.startsWith(input)))return null;
            else throw new IOException("Estrutura do cache diferente da esperada.");
        }
        if(out.isEmpty())return null;
        if(out.startsWith(".")||out.equals("_legacy_mod")&&!mod||out.startsWith("_legacy_mod/")&&!mod)throw new IOException("Caminho reservado no ZIP.");
        return out;
    }
}
