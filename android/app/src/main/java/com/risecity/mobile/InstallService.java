package com.risecity.mobile;

import android.app.*;
import android.content.*;
import android.os.*;
import android.util.Log;
import org.json.*;
import java.io.*;
import java.net.*;
import java.security.MessageDigest;
import java.util.*;
import java.util.zip.*;

public final class InstallService extends Service {
    static final String START="com.risecity.mobile.INSTALL", CANCEL="com.risecity.mobile.CANCEL";
    private static final String CHANNEL="rise_installation";
    private static final int NOTIFICATION=1001;
    private static final long MARGIN=160L*1024*1024;
    static final class State {
        final String title,detail;
        final int percent;
        final long done,total,speed,updatedAt;
        final boolean running,download;
        State(String title,String detail,int percent,long done,long total,long speed,boolean running,boolean download){
            this.title=title;this.detail=detail;this.percent=percent;this.done=done;this.total=total;
            this.speed=speed;this.running=running;this.download=download;this.updatedAt=SystemClock.elapsedRealtime();
        }
    }
    static volatile State state=new State("","",0,0,0,0,false,false);
    private volatile boolean cancelled;
    private volatile HttpURLConnection connection;
    private volatile boolean active;
    private long lastNotice;
    private PowerManager.WakeLock wakeLock;
    @Override public IBinder onBind(Intent i){return null;}
    @Override public int onStartCommand(Intent intent,int flags,int startId){
        if(intent==null){stopSelf();return START_NOT_STICKY;}
        if(CANCEL.equals(intent.getAction())){
            cancelled=true;
            if(connection!=null)connection.disconnect();
            if(!active)stopSelf();
            return START_NOT_STICKY;
        }
        if(!START.equals(intent.getAction())||active)return START_NOT_STICKY;
        if (!Config.INSTALL_COMPATIBLE) {
            publish("Instalação indisponível","Aguardando perfil de arquivos compatível.",0,0,0,0,false,false);
            stopSelf();return START_NOT_STICKY;
        }
        active=true; cancelled=false;
        publish("Preparando instalação","Verificando espaço disponível",0,0,0,0,false,true);
        createChannel();
        startForeground(NOTIFICATION,notification(state));
        PowerManager pm=(PowerManager)getSystemService(POWER_SERVICE);
        if(pm!=null){wakeLock=pm.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK,"RiseCity:Install");wakeLock.setReferenceCounted(false);wakeLock.acquire(6L*60*60*1000);}
        new Thread(this::runInstall,"rise-installer").start();
        return START_NOT_STICKY;
    }
    @Override public void onDestroy(){
        cancelled=true;
        if(connection!=null)connection.disconnect();
        if(wakeLock!=null&&wakeLock.isHeld())wakeLock.release();
        super.onDestroy();
    }
    private void runInstall(){
        try{
            File root=Config.gameDir(this), work=Config.work(this);
            mkdir(work);
            recover(root,work);
            File stage=new File(work,"staging"), archives=new File(work,"archives");
            remove(stage);mkdir(stage);mkdir(archives);
            File base=new File(archives,"data_risecity.zip"), mod=new File(archives,"cache_risecity.zip");
            long have=downloadedLength(base,Config.BASE_BYTES)+downloadedLength(mod,Config.MOD_BYTES);
            long need=Config.TOTAL-have+Config.BASE_UNPACKED+Config.MOD_UNPACKED+MARGIN;
            if(root.getUsableSpace()<need)throw new IOException("Espaço insuficiente. Libere aproximadamente "+Config.bytes(need)+" para instalar.");
            download(base,Config.BASE_URL,Config.BASE_BYTES,Config.BASE_HASH,0,"data base");
            extract(base,stage,false,Config.BASE_UNPACKED,"Instalando data base",1);
            // The base remains installed in staging before the cache is fetched.
            download(mod,Config.MOD_URL,Config.MOD_BYTES,Config.MOD_HASH,Config.BASE_BYTES,"cache");
            extract(mod,stage,true,Config.MOD_UNPACKED,"Aplicando cache",2);
            checkCancelled();
            if(!new File(stage,"multiplayer/multiplayer.bin").isFile()||!new File(stage,"data/data.bin").isFile())
                throw new IOException("Os arquivos essenciais da data não foram encontrados.");
            publish("Finalizando instalação","Registrando os arquivos do Rise City",99,0,0,0,false,true);
            commit(root,work,stage);
            try{remove(archives);}catch(IOException e){Log.w("RiseCity","Não foi possível limpar os ZIPs temporários");}
            publish("Arquivos instalados","Motor do jogo ainda não integrado.",100,0,0,0,false,false);
        }catch(Exception e){
            boolean isCancelled=cancelled||e instanceof InterruptedIOException;
            String detail=isCancelled?"Seus downloads válidos foram preservados. Toque em instalar para continuar.":friendly(e);
            Log.w("RiseCity","Instalação interrompida: "+e.getClass().getSimpleName());
            publish(isCancelled?"Instalação pausada":"Falha na instalação",detail,0,0,0,0,false,false);
        }finally{
            if(connection!=null)connection.disconnect();connection=null;
            active=false;
            if(wakeLock!=null&&wakeLock.isHeld())wakeLock.release();
            stopForeground(STOP_FOREGROUND_REMOVE);stopSelf();
        }
    }
    private String friendly(Exception e){
        String msg=e.getMessage();
        if(e instanceof UnknownHostException)return "Sem acesso à internet. Confira sua conexão e tente novamente.";
        if(e instanceof SocketTimeoutException)return "Conexão demorou demais. Tente novamente para continuar.";
        if(e instanceof SSLExceptionWrapper)return "Não foi possível establecer uma conexão segura.";
        if(msg==null||msg.length()>220)return "Não foi possível concluir. Revise a conexão e o armazenamento.";
        return msg;
    }
    private static final class SSLExceptionWrapper extends IOException{SSLExceptionWrapper(){super("Falha na conexão segura.");}}
    private void download(File out,String url,long size,String hash,long offset,String name)throws Exception{
        checkCancelled();
        File part=new File(out.getParentFile(),out.getName()+".part");
        if(out.isFile()){
            if(out.length()==size&&verify(out,hash,size,offset,name))return;
            remove(out);
        }
        if(part.length()>size)remove(part);
        if(part.isFile()&&part.length()==size){
            if(verify(part,hash,size,offset,name)){rename(part,out);return;}
            remove(part);
        }
        long start=part.isFile()?part.length():0;
        publish("Baixando "+name+"…",name.equals("data base")?"Etapa 1 de 2":"Etapa 2 de 2",downloadPercent(offset+start),offset+start,Config.TOTAL,0,true,true);
        HttpURLConnection c=(HttpURLConnection)new URL(url).openConnection();
        connection=c;
        c.setConnectTimeout(20000);c.setReadTimeout(35000);
        c.setInstanceFollowRedirects(true);
        c.setRequestProperty("Accept-Encoding","identity"); c.setRequestProperty("User-Agent","RiseCity/1.0.0");
        if(start>0)c.setRequestProperty("Range","bytes="+start+"-");
        int code;
        try{code=c.getResponseCode();}catch(javax.net.ssl.SSLException e){throw new SSLExceptionWrapper();}
        if(!"https".equalsIgnoreCase(c.getURL().getProtocol()))throw new IOException("Redirecionamento inseguro bloqueado.");
        if(code==200){start=0;}
        else if(code==206){
            String range=c.getHeaderField("Content-Range");
            if(range==null||!range.startsWith("bytes "+start+"-")||!range.endsWith("/"+size))throw new IOException("O servidor retornou uma parte inválida. Limpe os arquivos temporários e tente novamente.");
        }else{throw new IOException("Servidor de arquivos indisponível (HTTP "+code+").");}
        long received=start, rate=0, lastProgress=0;
        TransferEstimate estimate=new TransferEstimate(SystemClock.elapsedRealtime(),start);
        try(InputStream in=new BufferedInputStream(c.getInputStream(),262144);
            OutputStream fos=new BufferedOutputStream(new FileOutputStream(part,start>0),262144)){
            byte[] chunk=new byte[262144];int count;
            while((count=in.read(chunk))!=-1){
                checkCancelled();received+=count;
                if(received>size)throw new IOException("Arquivo recebido excede o tamanho esperado.");
                fos.write(chunk,0,count);
                long now=SystemClock.elapsedRealtime();
                rate=estimate.update(now,received);
                if(now-lastProgress>=300){
                    publish("Baixando "+name+"…",name.equals("data base")?"Etapa 1 de 2":"Etapa 2 de 2",downloadPercent(offset+received),offset+received,Config.TOTAL,rate,true,true);lastProgress=now;
                }
            }
        }finally{c.disconnect();connection=null;}
        checkCancelled();
        if(received!=size||part.length()!=size)throw new IOException("Download incompleto. Toque para continuar.");
        if(!verify(part,hash,size,offset,name)){remove(part);throw new IOException("A verificação SHA-256 falhou. O arquivo inválido foi removido.");}
        rename(part,out);
    }
    private int downloadPercent(long n){return (int)Math.min(100,n*100/Config.TOTAL);}
    private boolean verify(File f,String expected,long size,long offset,String name)throws Exception{
        MessageDigest md=MessageDigest.getInstance("SHA-256");
        long done=0,last=0;
        try(InputStream in=new BufferedInputStream(new FileInputStream(f),262144)){
            byte[] b=new byte[262144];int n;
            while((n=in.read(b))!=-1){checkCancelled();md.update(b,0,n);done+=n;
                long now=SystemClock.elapsedRealtime();
                if(now-last>450){publish("Verificando "+name+"…","SHA-256 · integridade dos arquivos",(int)(done*100/size),done,size,0,false,true);last=now;}}
        }
        StringBuilder sb=new StringBuilder();for(byte b:md.digest())sb.append(String.format(Locale.ROOT,"%02x",b&255));
        return done==size&&expected.equalsIgnoreCase(sb.toString());
    }
    private void extract(File archive,File stage,boolean mod,long total,String title,int phase)throws Exception{
        long done=0,last=0; int entries=0; String stagePath=stage.getCanonicalPath()+File.separator;
        publish(title+"…","Etapa "+phase+" de 2 · extração",0,0,total,0,false,true);
        try(ZipFile zip=new ZipFile(archive)){
            Enumeration<? extends ZipEntry> all=zip.entries();
            byte[] buf=new byte[262144];
            while(all.hasMoreElements()){
                checkCancelled();
                ZipEntry e=all.nextElement();if(++entries>10000)throw new IOException("O ZIP excede o limite de entradas.");
                String path=ArchivePaths.map(e.getName(),mod);
                if(path==null){if(e.getSize()>0)done+=e.getSize();continue;}
                File dest=new File(stage,path);
                if(!dest.getCanonicalPath().startsWith(stagePath))throw new IOException("Caminho de extração inseguro.");
                if(e.isDirectory()){mkdir(dest);continue;}
                long expected=e.getSize();
                if(expected<0||expected>total||done+expected>total)throw new IOException("Tamanho de extração inválido.");
                mkdir(dest.getParentFile());
                if(dest.isDirectory())throw new IOException("Conflito de arquivo e pasta.");
                long written=0;CRC32 crc=new CRC32();
                try(InputStream in=new BufferedInputStream(zip.getInputStream(e),262144);
                    OutputStream out=new BufferedOutputStream(new FileOutputStream(dest),262144)){
                    int n;while((n=in.read(buf))!=-1){
                        checkCancelled();written+=n;done+=n;
                        if(written>expected||done>total)throw new IOException("O ZIP excedeu o limite de extração.");
                        out.write(buf,0,n);crc.update(buf,0,n);
                        long now=SystemClock.elapsedRealtime();
                        if(now-last>300){publish(title+"…","Etapa "+phase+" de 2 · extração",(int)(done*100/total),done,total,0,false,true);last=now;}
                    }
                }
                if(written!=expected||(e.getCrc()!=-1&&crc.getValue()!=e.getCrc()))throw new IOException("Arquivo corrompido durante a extração.");
            }
        }
        publish(title+"…","Etapa "+phase+" de 2 · extração concluída",100,total,total,0,false,true);
    }
    private void commit(File root,File work,File stage)throws Exception{
        File backup=new File(work,"rollback"), journal=new File(work,"commit.json");
        remove(backup);mkdir(backup);
        File[] list=stage.listFiles();if(list==null||list.length==0)throw new IOException("Nenhum arquivo para instalar.");
        JSONArray plan=new JSONArray();
        for(File f:list){String name=f.getName();if(name.startsWith("."))throw new IOException("Arquivo reservado.");
            JSONObject o=new JSONObject();o.put("name",name);o.put("old",new File(root,name).exists());plan.put(o);}
        if(Config.marker(this).exists())rename(Config.marker(this),new File(backup,".rise_installed"));
        File pendingJournal=new File(work,"commit.tmp");write(pendingJournal,plan.toString());rename(pendingJournal,journal);
        try{
            for(File f:list){
                File dest=new File(root,f.getName());
                if(dest.exists())rename(dest,new File(backup,f.getName()));
                rename(f,dest);
            }
            File newMarker=new File(work,"installed.tmp");write(newMarker,Config.INSTALL_ID);rename(newMarker,Config.marker(this));
            remove(journal);remove(backup);remove(stage);
        }catch(Exception e){recover(root,work);throw e;}
    }
    private void recover(File root,File work)throws Exception{
        File journal=new File(work,"commit.json"), backup=new File(work,"rollback");
        if(!journal.exists()){
            File prior=new File(backup,".rise_installed");
            if(prior.exists()&&!Config.marker(this).exists())rename(prior,Config.marker(this));
            return;
        }
        if(Config.installed(this)){remove(journal);remove(backup);return;}
        JSONArray plan=new JSONArray(readSmall(journal));
        for(int i=plan.length()-1;i>=0;i--){
            JSONObject o=plan.getJSONObject(i);String name=o.getString("name");
            if(name.startsWith(".")||name.contains("/")||name.contains("\\"))throw new IOException("Registro de recuperação inválido.");
            File original=new File(root,name), saved=new File(backup,name);
            if(saved.exists()){remove(original);rename(saved,original);}
            else if(!o.getBoolean("old"))remove(original);
        }
        File prior=new File(backup,".rise_installed");
        if(prior.exists())rename(prior,Config.marker(this));
        remove(journal);remove(backup);
    }
    private void publish(String title,String detail,int percent,long done,long total,long speed,boolean download,boolean running){
        state=new State(title,detail,Math.max(0,Math.min(100,percent)),done,total,speed,running,download);
        long now=SystemClock.elapsedRealtime();
        if(now-lastNotice>1200&&running){
            lastNotice=now;
            NotificationManager m=(NotificationManager)getSystemService(NOTIFICATION_SERVICE);
            if(m!=null)try{m.notify(NOTIFICATION,notification(state));}catch(Exception ignored){}
        }
    }
    private void createChannel(){
        if(Build.VERSION.SDK_INT>=26){NotificationChannel c=new NotificationChannel(CHANNEL,"Instalação Rise City",NotificationManager.IMPORTANCE_LOW);c.setDescription("Progresso da instalação de arquivos");getSystemService(NotificationManager.class).createNotificationChannel(c);}
    }
    private Notification notification(State s){
        PendingIntent open=PendingIntent.getActivity(this,0,new Intent(this,MainActivity.class).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP),PendingIntent.FLAG_UPDATE_CURRENT|PendingIntent.FLAG_IMMUTABLE);
        PendingIntent stop=PendingIntent.getService(this,1,new Intent(this,InstallService.class).setAction(CANCEL),PendingIntent.FLAG_UPDATE_CURRENT|PendingIntent.FLAG_IMMUTABLE);
        Notification.Builder b=Build.VERSION.SDK_INT>=26?new Notification.Builder(this,CHANNEL):new Notification.Builder(this);
        return b.setSmallIcon(android.R.drawable.stat_sys_download).setContentTitle("Rise City · "+s.title)
            .setContentText(s.detail).setProgress(100,s.percent,s.total<=0).setOnlyAlertOnce(true).setOngoing(s.running)
            .setContentIntent(open).addAction(android.R.drawable.ic_menu_close_clear_cancel,"Pausar",stop).build();
    }
    private void checkCancelled()throws InterruptedIOException{if(cancelled||Thread.currentThread().isInterrupted())throw new InterruptedIOException("Pausado");}
    private static long downloadedLength(File f,long max){
        File part=new File(f.getParentFile(),f.getName()+".part");
        return Math.max(0,Math.min(max,Math.max(f.length(),part.length())));
    }
    private static void mkdir(File f)throws IOException{if(!f.isDirectory()&&!f.mkdirs())throw new IOException("Não foi possível criar uma pasta.");}
    private static void rename(File a,File b)throws IOException{if(b.exists()||!a.renameTo(b))throw new IOException("Não foi possível mover os arquivos da instalação.");}
    private static void write(File f,String s)throws IOException{try(FileOutputStream o=new FileOutputStream(f)){o.write(s.getBytes("UTF-8"));o.getFD().sync();}}
    private static String readSmall(File f)throws IOException{
        if(f.length()>1048576)throw new IOException("Registro de instalação inválido.");
        try(InputStream in=new FileInputStream(f);ByteArrayOutputStream out=new ByteArrayOutputStream()){
            byte[] b=new byte[8192];int n;while((n=in.read(b))!=-1)out.write(b,0,n);return out.toString("UTF-8");}
    }
    static void remove(File f)throws IOException{if(!f.exists())return;File[] kids=f.listFiles();if(kids!=null)for(File k:kids)remove(k);if(!f.delete())throw new IOException("Não foi possível excluir arquivo temporário.");}
}
