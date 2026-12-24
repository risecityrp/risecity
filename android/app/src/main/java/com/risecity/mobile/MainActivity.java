package com.risecity.mobile;

import android.Manifest;
import android.app.*;
import android.content.*;
import android.content.pm.PackageManager;
import android.graphics.*;
import android.graphics.drawable.GradientDrawable;
import android.os.*;
import android.text.*;
import android.view.*;
import android.widget.*;
import java.io.File;
import java.util.Locale;

public class MainActivity extends Activity {
    static final int WHITE=0xfff9f4ed, SOFT=0xffd5c4b9, ACCENT=0xffffcb7c, DARK=0xff1a100b, GREEN=0xffa4edb1;
    private FrameLayout root,main,progress;
    private ImageView logo,progressLogo;
    private LinearLayout identity,server,footer,actions,progressInfo;
    private TextView player,serverTitle,version,fileStatus,primary,detailButton,progressTitle,progressDetail,progressMetrics,percent,pause;
    private ProgressLine bar;
    private android.content.SharedPreferences prefs;
    private final Handler ui=new Handler(Looper.getMainLooper());
    private boolean active,progressVisible,probeRunning,installRequested;
    private long lastProbe;
    private String nickname="";
    private final Runnable ticker=new Runnable(){@Override public void run(){if(!active)return;refresh();ui.postDelayed(this,350);}};
    @Override public void onCreate(Bundle saved){
        super.onCreate(saved);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        prefs=getSharedPreferences("rise_city",MODE_PRIVATE);nickname=prefs.getString("nickname","");
        build();
        if(InstallService.state.running)showProgress(true);
        immersive();
    }
    @Override protected void onResume(){super.onResume();active=true;ui.removeCallbacks(ticker);ui.post(ticker);immersive();}
    @Override protected void onPause(){active=false;ui.removeCallbacks(ticker);super.onPause();}
    @Override public void onWindowFocusChanged(boolean f){super.onWindowFocusChanged(f);if(f)immersive();}
    private void immersive(){
        getWindow().getDecorView().setSystemUiVisibility(
            View.SYSTEM_UI_FLAG_FULLSCREEN|View.SYSTEM_UI_FLAG_HIDE_NAVIGATION|View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY|
            View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN|View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION|View.SYSTEM_UI_FLAG_LAYOUT_STABLE);
        if(Build.VERSION.SDK_INT>=30){
            WindowInsetsController c=getWindow().getInsetsController();
            if(c!=null){c.hide(WindowInsets.Type.systemBars());c.setSystemBarsBehavior(WindowInsetsController.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE);}
        }
    }
    private int dp(float n){return Math.round(n*getResources().getDisplayMetrics().density);}
    private TextView txt(String text,float sp,int color,boolean bold){
        TextView t=new TextView(this);t.setText(text);t.setTextSize(sp);t.setTextColor(color);t.setIncludeFontPadding(false);
        t.setTypeface(Typeface.create(bold?"sans-serif-medium":"sans-serif",Typeface.NORMAL));
        return t;
    }
    private GradientDrawable rounded(int color,int stroke,float radius){
        GradientDrawable g=new GradientDrawable();g.setColor(color);g.setCornerRadius(dp(radius));
        if(stroke!=0)g.setStroke(dp(1),stroke);return g;
    }
    private void place(FrameLayout container,View v,int width,int height,int left,int top){
        FrameLayout.LayoutParams p=new FrameLayout.LayoutParams(Math.max(1,width),Math.max(1,height));
        p.leftMargin=left;p.topMargin=top;v.setLayoutParams(p);
    }
    private void addFull(FrameLayout c,View v){c.addView(v,new FrameLayout.LayoutParams(-1,-1));}
    private LinearLayout column(){
        LinearLayout c=new LinearLayout(this);c.setOrientation(LinearLayout.VERTICAL);return c;
    }
    private void line(LinearLayout c,View v,int height){
        c.addView(v,new LinearLayout.LayoutParams(-1,height<0?height:dp(height)));
    }
    private void gap(LinearLayout c,int n){View v=new View(this);c.addView(v,new LinearLayout.LayoutParams(1,dp(n)));}
    private TextView clickable(String label,float sp,int fg,int bg,int stroke,Runnable action){
        TextView t=txt(label,sp,fg,true);t.setGravity(Gravity.CENTER);t.setBackground(rounded(bg,stroke,13));
        t.setClickable(true);t.setFocusable(true);t.setOnClickListener(v->action.run());
        t.setPadding(dp(12),0,dp(12),0);return t;
    }
    private ImageView logo(boolean small){
        ImageView v=new ImageView(this);v.setImageResource(R.drawable.rise_logo);v.setScaleType(ImageView.ScaleType.FIT_CENTER);
        v.setContentDescription("Rise City");return v;
    }
    private void build(){
        root=new FrameLayout(this);root.setBackgroundColor(DARK);
        ImageView bg=new ImageView(this);bg.setImageResource(R.drawable.rise_coast);bg.setScaleType(ImageView.ScaleType.CENTER_CROP);bg.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);addFull(root,bg);
        View shade=new View(this);
        GradientDrawable gradient=new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM,
            new int[]{0x78100805,0x07100805,0x10100805,0xcb100805});
        shade.setBackground(gradient);addFull(root,shade);
        main=new FrameLayout(this);progress=new FrameLayout(this);addFull(root,main);addFull(root,progress);progress.setVisibility(View.GONE);
        logo=logo(false);main.addView(logo);
        identity=column();identity.setGravity(Gravity.CENTER_VERTICAL);identity.setPadding(dp(13),0,dp(13),0);identity.setBackground(rounded(0xa51d130e,0x2cffffff,10));
        player=txt(nickname.isEmpty()?"Nome_Sobrenome":nickname,15,WHITE,true);player.setSingleLine(true);player.setEllipsize(TextUtils.TruncateAt.END);
        line(identity,player,-2);
        identity.setOnClickListener(v->editNickname());identity.setClickable(true);identity.setFocusable(true);
        identity.setContentDescription("Editar nome do jogador");main.addView(identity);
        server=column();server.setGravity(Gravity.CENTER_VERTICAL|Gravity.CENTER_HORIZONTAL);server.setPadding(dp(10),0,dp(10),0);server.setBackground(rounded(0x901d130e,0,10));
        serverTitle=txt("●  Consultando…",12,WHITE,true);serverTitle.setSingleLine(true);serverTitle.setGravity(Gravity.CENTER);line(server,serverTitle,-2);
        server.setContentDescription("Status do servidor. Toque para atualizar");server.setOnClickListener(v->{lastProbe=0;queryServer();});server.setClickable(true);server.setFocusable(true);main.addView(server);
        footer=column();footer.setGravity(Gravity.CENTER_VERTICAL);
        detailButton=clickable("⚙",22,WHITE,0xa51d130e,0x32ffffff,this::settings);
        detailButton.setContentDescription("Configurações e arquivos");detailButton.setPadding(0,0,0,0);
        line(footer,detailButton,42);main.addView(footer);
        version=txt("v"+Config.VERSION,12,WHITE,true);version.setGravity(Gravity.CENTER_VERTICAL);main.addView(version);
        actions=column();
        primary=clickable("JOGAR   ▶",20,WHITE,0xd81a1510,0x9affd39b,this::play);
        primary.setLetterSpacing(.035f);
        line(actions,primary,51);gap(actions,5);
        fileStatus=txt("Versão de desenvolvimento",11,WHITE,false);fileStatus.setGravity(Gravity.CENTER);fileStatus.setSingleLine(true);
        line(actions,fileStatus,18);main.addView(actions);
        progressLogo=logo(true);progress.addView(progressLogo);
        progressInfo=column();progressInfo.setPadding(dp(6),dp(6),dp(6),dp(5));
        LinearLayout heading=new LinearLayout(this);heading.setOrientation(LinearLayout.HORIZONTAL);heading.setGravity(Gravity.CENTER_VERTICAL);
        progressTitle=txt("Preparando instalação…",18,WHITE,true);progressTitle.setSingleLine(true);progressTitle.setEllipsize(TextUtils.TruncateAt.END);
        heading.addView(progressTitle,new LinearLayout.LayoutParams(0,-2,1f));
        percent=txt("0%",18,ACCENT,true);heading.addView(percent,new LinearLayout.LayoutParams(-2,-2));
        line(progressInfo,heading,-2);gap(progressInfo,8);
        bar=new ProgressLine(this);line(progressInfo,bar,7);gap(progressInfo,8);
        progressDetail=txt("Verificando espaço disponível",12,WHITE,false);progressDetail.setMaxLines(2);line(progressInfo,progressDetail,-2);gap(progressInfo,4);
        progressMetrics=txt("",12,WHITE,false);progressMetrics.setMaxLines(2);line(progressInfo,progressMetrics,-2);progress.addView(progressInfo);
        pause=clickable("PAUSAR",12,WHITE,0xc81f140e,0x60ffffff,()->{
            if(InstallService.state.running||installRequested){
                startService(new Intent(this,InstallService.class).setAction(InstallService.CANCEL));
                pause.setText("PAUSANDO…");pause.setEnabled(false);
            }else showProgress(false);
        });progress.addView(pause);
        root.addOnLayoutChangeListener((v,l,t,r,b,ol,ot,or,ob)->{if(r-l!=or-ol||b-t!=ob-ot)relayout(r-l,b-t);});
        setContentView(root);
    }
    private void relayout(int w,int h){
        if(w<=0||h<=0)return;
        int m=dp(18),top=dp(14);
        int iw=Math.min(dp(230),(int)(w*.31f)),sw=Math.min(dp(188),(int)(w*.28f));
        place(main,identity,iw,dp(42),m,top);place(main,server,sw,dp(37),w-m-sw,top);
        int logoSize=Math.min((int)(w*.44),(int)(h*.90));
        place(main,logo,logoSize,logoSize,(w-logoSize)/2,Math.max(dp(4),(int)(h*.47-logoSize/2)));
        int aw=Math.min(dp(205),(int)(w*.32f)),ah=dp(74);
        place(main,actions,aw,ah,w-m-aw,h-m-ah);
        place(main,footer,dp(42),dp(42),m,h-m-dp(42));
        place(main,version,dp(100),dp(42),m+dp(54),h-m-dp(42));
        int pw=Math.min((int)(w*.65),dp(620)),ph=dp(115);
        int psize=Math.min((int)(h*.60),w/3);
        int ptop=Math.max(dp(4),(h-ph-psize)/2-dp(8));
        place(progress,progressLogo,psize,psize,(w-psize)/2,ptop);
        int y=Math.max(ptop+psize-dp(4),h-dp(134));
        if(y+ph>h-m)y=h-m-ph;
        place(progress,progressInfo,pw,ph,(w-pw)/2,y);
        int buttonW=Math.min(dp(100),(int)(w*.13f));
        place(progress,pause,buttonW,dp(36),w-m-buttonW,h-m-dp(36));
    }
    private void refresh(){
        if(!probeRunning&&(lastProbe==0||SystemClock.elapsedRealtime()-lastProbe>25000))queryServer();
        InstallService.State s=InstallService.state;
        if(s.running){installRequested=false;if(!progressVisible)showProgress(true);}
        if(installRequested&& !s.running){
            progressTitle.setText("Preparando instalação…");progressDetail.setText("Aguarde o serviço de arquivos.");percent.setText("0%");
        }else if(progressVisible){
            progressTitle.setText(s.title.isEmpty()?"Preparando instalação…":s.title);
            progressDetail.setText(s.detail);percent.setText(s.percent+"%");bar.setProgress(s.percent);
            if(s.total>0){
                String metric=Config.bytes(s.done)+" de "+Config.bytes(s.total);
                if(s.download){
                    long age=SystemClock.elapsedRealtime()-s.updatedAt;
                    if(age>=5000){metric+="  •  Aguardando rede…";}
                    else if(s.speed>0){
                        long remaining=Math.max(0,s.total-s.done);
                        long seconds=(remaining+s.speed-1)/s.speed;
                        metric+="  •  "+Config.bytes(s.speed)+"/s  •  ~"+formatEta(seconds);
                    }else metric+="  •  Calculando tempo…";
                }
                progressMetrics.setText(metric);
            }else progressMetrics.setText(s.running?"Concluindo operação":"");
            pause.setEnabled(true);pause.setText(s.running?"PAUSAR":"VOLTAR");
        }
        primary.setText("JOGAR   ▶");
        fileStatus.setText(GameBridge.independentAvailable(this)?"Cliente integrado":"Versão de desenvolvimento");
    }
    private String formatEta(long secs){
        if(secs>=3600){long mins=(secs+30)/60;return String.format(Locale.ROOT,"%dh %02dm",mins/60,mins%60);}
        if(secs>=120)return ((secs+30)/60)+" min";
        if(secs>=60)return String.format(Locale.ROOT,"%dm %02ds",secs/60,(secs%60)/5*5);
        if(secs>=10)return ((secs+2)/5*5)+" s";
        return secs+" s";
    }
    private void showProgress(boolean value){
        progressVisible=value;main.setVisibility(value?View.GONE:View.VISIBLE);progress.setVisibility(value?View.VISIBLE:View.GONE);immersive();
    }
    private void play(){
        if(nickname.isEmpty()){editNickname();return;}
        if(GameBridge.start(this,nickname))return;
        new AlertDialog.Builder(this).setTitle("Cliente em integração")
            .setMessage("O launcher está pronto para receber o motor autorizado. Esta versão de desenvolvimento não abre outro aplicativo e não simula a entrada no jogo.")
            .setPositiveButton("Entendi",null).show();
    }
    private void confirmInstall(){
        new AlertDialog.Builder(this).setTitle("Arquivos ainda não compatíveis")
            .setMessage("A data atual usa o formato ReSA; o cache é um mod do cliente clássico. Não vamos baixar arquivos que ainda não foram validados com o motor integrado.")
            .setPositiveButton("Entendi",null).show();
    }
    private void startInstall(){
        if(InstallService.state.running){showProgress(true);return;}
        if(Build.VERSION.SDK_INT>=33&&checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS)!=PackageManager.PERMISSION_GRANTED){
            requestPermissions(new String[]{Manifest.permission.POST_NOTIFICATIONS},41);
        }
        installRequested=true;showProgress(true);
        try{Intent i=new Intent(this,InstallService.class).setAction(InstallService.START);
            if(Build.VERSION.SDK_INT>=26)startForegroundService(i);else startService(i);
        }catch(Exception e){installRequested=false;showProgress(false);Toast.makeText(this,"Não foi possível iniciar a instalação.",Toast.LENGTH_LONG).show();}
        ui.postDelayed(()->{if(installRequested&&!InstallService.state.running){installRequested=false;showProgress(false);Toast.makeText(this,"O instalador não iniciou. Tente novamente.",Toast.LENGTH_LONG).show();}},3500);
    }
    @Override public void onRequestPermissionsResult(int request,String[] permissions,int[] results){
        super.onRequestPermissionsResult(request,permissions,results);
    }
    private void editNickname(){
        EditText input=new EditText(this);input.setSingleLine(true);input.setText(nickname);input.setHint("Nome_Sobrenome");
        input.setTextSize(19);input.setFilters(new InputFilter[]{new InputFilter.LengthFilter(24)});
        input.setInputType(android.text.InputType.TYPE_CLASS_TEXT|android.text.InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);
        FrameLayout pad=new FrameLayout(this);pad.setPadding(dp(24),dp(8),dp(24),0);pad.addView(input,new FrameLayout.LayoutParams(-1,-2));
        AlertDialog dlg=new AlertDialog.Builder(this).setTitle("Nome do jogador").setView(pad).setNegativeButton("Cancelar",null).setPositiveButton("Salvar",null).create();
        dlg.setOnShowListener(x->dlg.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v->{
            String value=input.getText().toString().trim();
            if(!value.matches("[A-Za-z0-9]{2,}_[A-Za-z0-9]{2,}")||value.length()>24){input.setError("Use Nome_Sobrenome, de 5 a 24 caracteres.");return;}
            nickname=value;prefs.edit().putString("nickname",nickname).apply();player.setText(nickname);dlg.dismiss();
        }));
        dlg.show();input.requestFocus();dlg.getWindow().setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_STATE_ALWAYS_VISIBLE);
    }
    private void settings(){
        if(InstallService.state.running){showProgress(true);return;}
        String dir;try{dir=Config.gameDir(this).getAbsolutePath();}catch(Exception e){dir="Indisponível";}
        new AlertDialog.Builder(this).setTitle("Arquivos do Rise City")
            .setMessage("Servidor: "+Config.HOST+":"+Config.PORT+"\nPacote: com.risecity.mobile\n\nData + cache: "+Config.bytes(Config.TOTAL)+"\nStatus: "+(Config.installed(this)?"Instalados":"Não instalados")+"\n\nPasta: "+dir+"\n\nO download está pausado nesta versão até confirmarmos a compatibilidade da data com o motor independente.")
            .setPositiveButton("Instalar / reparar",(d,w)->confirmInstall())
            .setNeutralButton("Limpar temporários",(d,w)->new AlertDialog.Builder(this).setTitle("Limpar downloads temporários?")
                .setMessage("Os downloads parciais serão removidos. Os arquivos já instalados serão preservados.")
                .setNegativeButton("Cancelar",null).setPositiveButton("Limpar",(a,b)->new Thread(()->{
                    try{InstallService.remove(new File(Config.work(this),"archives"));runOnUiThread(()->Toast.makeText(this,"Downloads temporários removidos.",Toast.LENGTH_SHORT).show());}
                    catch(Exception e){runOnUiThread(()->Toast.makeText(this,"Não foi possível limpar os arquivos.",Toast.LENGTH_LONG).show());}
                },"rise-clean").start()).show())
            .setNegativeButton("Fechar",null).show();
    }
    private void queryServer(){
        if(probeRunning)return;probeRunning=true;lastProbe=SystemClock.elapsedRealtime();
        serverTitle.setTextColor(WHITE);serverTitle.setText("●  Consultando…");
        new Thread(()->{
            ServerProbe.Result result=ServerProbe.query();
            runOnUiThread(()->{
                probeRunning=false;
                if(result.answered){serverTitle.setText("●  "+result.players+"/"+result.maxPlayers+"  ·  "+result.latency+" ms");serverTitle.setTextColor(GREEN);}
                else{serverTitle.setText("●  Sem resposta");serverTitle.setTextColor(WHITE);}
            });
        },"rise-server-status").start();
    }
    private final class ProgressLine extends View{
        final Paint p=new Paint(Paint.ANTI_ALIAS_FLAG);int pos;
        ProgressLine(Context c){super(c);setContentDescription("Progresso da instalação");}
        void setProgress(int value){pos=value;invalidate();setContentDescription("Progresso "+value+"%");}
        @Override protected void onDraw(Canvas c){super.onDraw(c);float h=getHeight(),w=getWidth();p.setShader(null);p.setColor(0x48ffffff);c.drawRoundRect(0,0,w,h,h/2,h/2,p);
            float end=w*pos/100f;if(end<=0)return;
            p.setShader(new LinearGradient(0,0,Math.max(1,end),0,new int[]{0xffffaf59,0xffffdc9e},null,Shader.TileMode.CLAMP));
            c.drawRoundRect(0,0,end,h,h/2,h/2,p);p.setShader(null);}
    }
}
