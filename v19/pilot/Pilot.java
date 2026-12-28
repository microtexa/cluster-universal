package br.microtexa.cluster;
import android.app.*;
import android.content.*;
import android.graphics.*;
import android.graphics.drawable.GradientDrawable;
import android.os.*;
import android.view.*;
import android.widget.*;
import java.util.Locale;
import java.io.*;

public final class Pilot extends MainActivity {
 static volatile Journal journal;
 static final int SAVE_LOG=18440;
 File pending;
 @Override void log(String message){
  Journal j=journal;
  if(j!=null)j.add("Bluetooth",message);
  super.log(message);
 }
 void note(String s){Toast.makeText(this,s,Toast.LENGTH_LONG).show();}
 void exportLog(boolean share){
  long n=now();String summary;
  synchronized(data){
   summary="Módulo  "+identity+"\nÚltima negativa  "+lastNegative+"\nAndroid "+Build.VERSION.RELEASE+"  •  "+Build.MODEL+"\nEstado atual  "+status.getText()+
    "\nBluetooth pronto  "+(transportReady?"sim":"não")+"\nTensão OBD  "+f(data.get(256,n),2)+" V    ECU  "+f(data.get(66,n),2)+" V"+
    "\nMotor  "+f(data.get(12,n),0)+" rpm    Velocidade  "+f(data.get(13,n),0)+" km/h"+
    "\nArrefecimento  "+f(data.get(5,n),0)+" °C    Consumo  "+f(data.get(94,n),2)+" L/h"+
    "\nInjeção  "+mil(n)+"\n— indica leitura indisponível. O registro pode conter identificadores do veículo.";
  }
  journal.export(summary,file->runOnUiThread(()->{
   if(isFinishing()||isDestroyed())return;
   if(file==null){note("Falha ao gerar o relatório. Confira o espaço disponível.");return;}
   try{
    if(share){
     android.net.Uri u=ReportProvider.uri(file);
     Intent send=new Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_STREAM,u);
     send.setClipData(ClipData.newRawUri("Relatório",u));
     send.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
     startActivity(Intent.createChooser(send,"Compartilhar relatório TXT"));
    }else{
     pending=file;
     startActivityForResult(new Intent(Intent.ACTION_CREATE_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE)
      .setType("text/plain").putExtra(Intent.EXTRA_TITLE,file.getName().substring(0,23)+".txt"),SAVE_LOG);
    }
   }catch(RuntimeException e){note("Não foi possível abrir o seletor. Tente a outra opção de envio.");}
  }));
 }
 @Override protected void onSaveInstanceState(Bundle b){
  if(pending!=null)b.putString("report",pending.getName());
  super.onSaveInstanceState(b);
 }
 @Override protected void onActivityResult(int code,int result,Intent intent){
  if(code!=SAVE_LOG){super.onActivityResult(code,result,intent);return;}
  File src=pending;pending=null;
  if(result!=RESULT_OK)return;
  if(src==null||intent==null||intent.getData()==null){note("Gere o relatório novamente.");return;}
  android.net.Uri dest=intent.getData();
  new Thread(()->{
   try(OutputStream out=getContentResolver().openOutputStream(dest,"wt")){
    if(out==null)throw new IOException();
    Journal.copy(src,out);
   }catch(Exception e){runOnUiThread(()->note("Falha ao salvar. Tente a pasta Downloads."));return;}
   runOnUiThread(()->note("Relatório salvo na pasta escolhida."));
  }).start();
 }
 final Telemetry data=new Telemetry();
 volatile long nextVolt;
 static final int BG=0xff08121f,CARD=0xff132338,WHITE=0xfff2f7ff,MUTE=0xffa7bed2,MINT=0xff59ebc2,GOLD=0xffffbb62;
 static long now(){return SystemClock.elapsedRealtime();}
 final ElmChannel channel=new ElmChannel();
 final ElmChannel.Port port=new ElmChannel.Port(){
  public boolean alive(int gen){return sessionAlive(gen)&&transportReady;}
  public boolean write(String cmd,int gen){return sendRaw(cmd,gen);}
  public void trace(String event){journal.add("ELM",event);}
 };
 volatile String identity="Sem identificação";
 volatile String lastNegative="Nenhuma";
 volatile boolean headerMode;
 @Override void onRx(String part){if(part!=null)channel.feed(part,sessionGen,port);}
 @Override void clearTelemetry(){super.clearTelemetry();if(data!=null)data.reset();nextVolt=0;}
 @Override String sendAndWaitInner(String q,int timeout,int gen){
  if(!port.alive(gen))return "";
  String value=ask(q,timeout,gen);
  if(now()>=nextVolt&&!diagBusy&&!channel.blocked(gen)&&port.alive(gen)
    &&(q.startsWith("21")||q.startsWith("01")||q.equals("3E00"))){
   ask("ATRV",3000,gen);
  }
  return value;
 }
 String ask(String cmd,int timeout,int gen){
  String q=cmd.toUpperCase(Locale.US).trim();
  int min=q.equals("0100")||q.equals("010C")||q.equals("ATSI")||q.equals("ATFI")?20000:q.startsWith("AT")?3500:6500;
  long t=now();
  String result=channel.exchange(q,gen,Math.max(timeout,min),port,headerMode);
  if(!port.alive(gen))return "";
  journal.add("Consulta",q+"  →  "+(result.isEmpty()?"sem resposta válida":result.replace('\r',' ').replace('\n',' '))+"  ("+(now()-t)+" ms)");
  if(channel.blocked(gen)){elmReady=false;setStatus("Aguardando > do Kingbolen. Se persistir, pare e reconecte.");return "";}
  if(q.equals("ATRV"))nextVolt=now()+5000;
  String frame=headerMode?"":ElmChannel.frame(q,result);
  if(frame.startsWith("7F")){
   lastNegative=frame.substring(0,6)+(frame.endsWith("11")?" • serviço não suportado":" • resposta negativa");
   log("ECU • "+lastNegative+" • consulta "+q);
  }
  if(!frame.isEmpty())result=frame;
  if(!result.isEmpty()){
   if(!headerMode)data.ingest(q,result,now());
   if(q.startsWith("AT")||frame.startsWith("41"))super.handleResp(result);
  }
  return result;
 }
 boolean setup(int gen,String... commands){
  for(String q:commands){
   if(!port.alive(gen)||channel.blocked(gen))return false;
   if(!ElmChannel.payload(q,sendAndWait(q,3500,gen)).equals("OK"))return false;
  }
  return true;
 }
 @Override boolean initElmSession(int gen){
  elmReady=false;renaultSession=false;renaultLive=false;diagMode=false;
  if(channel.blocked(gen)){setStatus("Sem > do Kingbolen • pare e reconecte se persistir");return false;}
  boolean ready=sondaKwp(gen);
  if(!port.alive(gen))return false;
  elmReady=ready&&!channel.blocked(gen);
  if(!elmReady&&!channel.blocked(gen))setStatus("Sem leitura de sensores • consulte o relatório");
  return elmReady;
 }
 @Override boolean sondaKwp(int gen){
  if(!port.alive(gen)||channel.blocked(gen))return false;
  identity="Sem identificação";lastNegative="Nenhuma";
  String id=sendAndWait("ATI",4500,gen);
  if(!ElmChannel.compact(id).contains("ELM")){
   setStatus("Adaptador sem identificação ELM • feche o Ediag e reconecte");return false;
  }
  sendAndWait("ATRV",3500,gen);
  for(String proto:new String[]{"5","4"}){
   if(!port.alive(gen)||channel.blocked(gen))return false;
   setStatus("KWP "+proto+" • identificando módulo 7A");
   if(!setup(gen,"ATE0","ATL0","ATS0","ATH0","ATAT0","ATSTFF","ATIB10","ATSH817AF1","ATIIA7A","ATSP"+proto))continue;
   sleepGen(1100,gen);
   String init=sendAndWait(proto.equals("5")?"ATFI":"ATSI",20000,gen);
   String status=ElmChannel.compact(init);
   if(!status.endsWith("OK")||status.contains("ERROR"))continue;
   sendAndWait("10A0",7000,gen);
   String ident=sendAndWait("2180",7000,gen);
   if(!ident.startsWith("6180")||ident.length()<8){
    log("KWP "+proto+" • identificação 2180 não confirmada");continue;
   }
   String source="";
   if(setup(gen,"ATH1")){
    headerMode=true;
    try{source=ElmChannel.source7A(sendAndWait("2180",7000,gen));}
    finally{headerMode=false;}
   }
   if(!setup(gen,"ATH0"))return false;
   if(!source.equals(ident)){
    identity="6180 recebido • origem não confirmada";log(identity);continue;
   }
   identity="KWP "+proto+" • origem 7A confirmada • modelo pendente";
   log(identity+" • "+ident);
   renaultSession=true;
   String rpm=sendAndWait("010C",10000,gen);
   if(rpm.startsWith("410C")&&rpm.length()>=8)return sondaOk("KWP 7A • RPM");
   if(port.alive(gen)&&!channel.blocked(gen)&&scan21(gen)){
    setStatus("7A • quadros Renault sem conversão");return true;
   }
   renaultSession=false;
  }
  if(!port.alive(gen)||channel.blocked(gen))return false;
  setStatus("Tentando OBD automático • consulta de suporte");
  sendAndWait("ATWS",5500,gen);
  if(!setup(gen,"ATE0","ATL0","ATS0","ATH0","ATSP0"))return false;
  String supported=sendAndWait("0100",22000,gen);
  if(!supported.startsWith("4100")||supported.length()<12)return false;
  renaultLive=false;
  return sondaOk("OBD padrão • lista de PIDs recebida");
 }
 int dp(int x){return Math.round(getResources().getDisplayMetrics().density*x);}
 LinearLayout column(){
  LinearLayout box=new LinearLayout(this);box.setOrientation(1);box.setBackgroundColor(BG);box.setPadding(dp(8),dp(3),dp(8),dp(5));return box;
 }
 Button action(LinearLayout row,String label,boolean primary,View.OnClickListener listener){
  Button b=new Button(this);b.setAllCaps(false);b.setText(label);b.setTextSize(13);b.setMinWidth(0);b.setMinimumWidth(0);b.setTextScaleX(.96f);b.setSingleLine();b.setTypeface(Typeface.create("sans-serif-medium",0));
  b.setPadding(0,0,0,0);b.setTextColor(primary?BG:WHITE);b.setOnClickListener(listener);
  GradientDrawable g=new GradientDrawable();g.setCornerRadius(dp(12));g.setColor(primary?MINT:CARD);
  b.setBackground(new android.graphics.drawable.RippleDrawable(android.content.res.ColorStateList.valueOf(0x55ffffff),g,null));
  LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(0,dp(48),1);lp.setMargins(dp(3),0,dp(3),0);row.addView(b,lp);return b;
 }
 @Override protected void onCreate(Bundle b){
  if(journal==null)journal=new Journal(ReportProvider.dir(this));
  if(b!=null&&b.getString("report")!=null)pending=new File(ReportProvider.dir(this),new File(b.getString("report")).getName());
  super.onCreate(b);
  btnLog.setOnClickListener(v->logPage());
  ViewGroup host=findViewById(android.R.id.content);
  legacy=host.getChildAt(0);
  LinearLayout layout=column();modern=layout;
  layout.addView(new Board(),new LinearLayout.LayoutParams(-1,0,1));
  LinearLayout bar=new LinearLayout(this);layout.addView(bar,-1,dp(48));
  action(bar,"Conectar",true,v->{data.newLog();btnBle.performClick();});
  action(bar,"Parar",false,v->btnStop.performClick());
  action(bar,"Sensores",false,v->details());
  action(bar,"Salvar log",false,v->exportLog(false));
  action(bar,"Log",false,v->logPage());
  action(bar,"Mais",false,v->more());
  action(bar,"Atualizar",false,v->checkUpdate());
  setContentView(layout);
 }
 View legacy,modern;
 boolean classic;
 void more(){
  new AlertDialog.Builder(this).setTitle("Cluster Universal 19").setItems(new String[]{"Computador de bordo","Diagnóstico da ECU","Bluetooth clássico (SPP)","Painel anterior e ajustes","Cancelar"},(dlg,i)->{
   if(i==0)btnTrip.performClick();
   if(i==1)btnEcu.performClick();
   if(i==2)btnSpp.performClick();
   if(i==3){
    classic=true;setContentView(legacy);
    Toast.makeText(this,"Use Voltar para retornar ao painel 19",Toast.LENGTH_LONG).show();
   }
  }).show();
 }
 @Override public void onBackPressed(){
  if(classic){classic=false;if(demo)stopAll();setContentView(modern);}
  else super.onBackPressed();
 }
 static String f(double v,int digits){
  return Double.isNaN(v)?"—":String.format(Locale.forLanguageTag("pt-BR"),"%."+digits+"f",v);
 }
 String mil(long n){
  double a=data.get(1,n);
  return Double.isNaN(a)?"Sem leitura":(a>=128?"Acesa":"Apagada")+"  •  "+((int)a&127)+" falha(s)";
 }
 void details(){
  long n=now();String s;
  synchronized(data){
   double rate=data.get(94,n),speed=data.get(13,n);
   s=identity+"\nÚltima negativa    "+lastNegative+"\nInjeção (MIL)    "+mil(n)+"\nTensão da ECU    "+f(data.get(66,n),2)+" V\nTensão OBD    "+f(data.get(256,n),2)+" V\nCarga    "+f(data.get(4,n),0)+" %\nBorboleta    "+f(data.get(17,n),0)+" %\nAr admitido    "+f(data.get(15,n),0)+" °C\nFluxo de ar    "+f(data.get(16,n),1)+" g/s\nMotor ligado    "+f(data.get(31,n),0)+" s\nConsumo    "+f(rate>0&&speed>0?speed/rate:Double.NaN,1)+" km/L\n\nFarol, pisca, portas e cinto sem mapeamento confirmado.\n— indica leitura indisponível.";
  }
  new AlertDialog.Builder(this).setTitle("Sensores • instante da consulta").setMessage(s).setPositiveButton("Fechar",null).show();
 }
 void logPage(){
  Dialog d=new Dialog(this,android.R.style.Theme_Material_NoActionBar_Fullscreen);
  LinearLayout page=column(),row=new LinearLayout(this);
  TextView t=new TextView(this);t.setTextSize(15);t.setTextColor(WHITE);t.setTypeface(Typeface.MONOSPACE);t.setTextIsSelectable(true);t.setPadding(dp(10),dp(8),dp(10),dp(8));
  ScrollView scroll=new ScrollView(this);scroll.addView(t);page.addView(scroll,new LinearLayout.LayoutParams(-1,0,1));page.addView(row,-1,dp(48));
  Runnable refresh=()->{t.setText("Prévia das últimas 600 consultas. Salvar log e Compartilhar incluem todo o histórico desta execução.\n"+data.report()+"\n\nTransporte Bluetooth\n"+logV.getText());scroll.post(()->scroll.fullScroll(View.FOCUS_DOWN));};
  action(row,"Voltar",false,v->d.dismiss());
  action(row,"Recarregar",false,v->refresh.run());
  action(row,"Copiar",false,v->((ClipboardManager)getSystemService(CLIPBOARD_SERVICE)).setPrimaryClip(ClipData.newPlainText("Cluster",t.getText())));
  action(row,"Salvar log",true,v->exportLog(false));
  action(row,"Compartilhar",false,v->new AlertDialog.Builder(this).setTitle("Compartilhar relatório?")
   .setMessage("O TXT inclui todo o histórico desta execução e pode conter identificadores do carro e do adaptador. Escolha um destino privado.")
   .setPositiveButton("Escolher app",(dialog,i)->exportLog(true)).setNegativeButton("Cancelar",null).show());
  d.setContentView(page);d.show();refresh.run();
 }
 class Board extends View{
  Paint p=new Paint(3);Bitmap[] car=new Bitmap[8];float angle=2,last;
  Typeface bold=Typeface.create("sans-serif-medium",0),normal=Typeface.create("sans-serif",0);
  Board(){
   super(Pilot.this);
   String[] names={"frente","45","lateral","135","traseira","225","270","tresquartos"};
   for(int i=0;i<8;i++)try(InputStream file=getAssets().open("clio_"+names[i]+".png")){car[i]=BitmapFactory.decodeStream(file);}catch(IOException e){}
   setContentDescription("Clio 360 graus. Arraste para girar.");
  }
  public boolean onTouchEvent(MotionEvent e){float x=e.getX();if(e.getAction()==2)angle=(angle+(x-last)*12/getWidth()+16)%8;last=x;invalidate();return true;}
  void text(Canvas c,String s,float x,float y,float size,int color,float width){
   p.setStyle(Paint.Style.FILL);p.setColor(color);p.setTextAlign(Paint.Align.CENTER);p.setTypeface(size>=25?bold:normal);p.setTextSize(size);
   float w=p.measureText(s);if(w>width)p.setTextSize(size*width/w);
   c.drawText(s,x,y,p);
  }
  void arc(Canvas c,float r,float a,float span,float stroke,int color){
   p.setStyle(Paint.Style.STROKE);p.setStrokeCap(Paint.Cap.ROUND);p.setStrokeWidth(stroke);p.setColor(color);c.drawArc(-r,-r,r,r,a,span,false,p);
  }
  void dial(Canvas c,float x,double value,int max,String unit,int col){
   c.save();c.translate(x,208);
   arc(c,120,145,250,11,0xff243850);
   for(int i=0;i<=40;i++)arc(c,i%5==0?102:105,145+i*6.25f,.22f,i%5==0?5:2,MUTE);
   if(!Double.isNaN(value)){
    float a=(float)Math.min(value/max,1)*250;
    if(a>0)arc(c,120,145,a,11,col);
    c.save();c.rotate(a+145);p.setColor(WHITE);p.setStrokeWidth(5);c.drawLine(87,0,132,0,p);c.restore();
   }
   text(c,f(value,0),0,19,79,WHITE,180);text(c,unit,0,56,24,col,150);
   text(c,"0",-96,103,19,MUTE,45);text(c,""+max,96,103,19,MUTE,66);c.restore();
  }
  protected void onDraw(Canvas c){
   float scale=Math.min(getWidth()/1200f,getHeight()/492f);c.save();c.translate((getWidth()-1200*scale)/2,(getHeight()-492*scale)/2);c.scale(scale,scale);
   long n=now();synchronized(data){
    boolean ecu=data.ecu>0&&n-data.ecu<10000,adapter=data.adapter>0&&n-data.adapter<16000;
    text(c,"MICROTEXA    /    CLIO  02",172,35,25,WHITE,330);
    text(c,transportReady?"●  Bluetooth":"○  Bluetooth",655,35,22,transportReady?MINT:MUTE,165);
    text(c,adapter?"●  Kingbolen":"○  Kingbolen",864,35,22,adapter?MINT:MUTE,180);
    text(c,ecu?"●  ECU   "+data.count:"○  ECU",1082,35,22,ecu?MINT:MUTE,195);
    dial(c,182,data.get(13,n),220,"km/h",MINT);dial(c,1018,data.get(12,n),8000,"rpm",GOLD);
    Bitmap b=car[Math.round(angle)%8];
    if(b!=null){float r=Math.min(465f/b.getWidth(),186f/b.getHeight());float w=r*b.getWidth()/2,h=r*b.getHeight()/2;
     p.setColor(WHITE);c.drawBitmap(b,null,new RectF(600-w,163-h,600+w,163+h),p);}
    text(c,"360°    •    Arraste para girar",600,282,21,MUTE,470);
    double light=data.get(1,n);
    String state=light>=128?"Injeção  •  "+mil(n):data.read>0&&n-data.read<10000?"Sensores em leitura":ecu&&n-data.raw<10000&&data.raw>0?"Renault 21xx   /   "+data.frames.size()+" quadros sem conversão":ecu&&!data.reason.isEmpty()?data.reason:adapter?"Adaptador ativo   /   aguardando ECU":transportReady?"Bluetooth ativo   /   aguardando adaptador":bleConnecting?"Buscando Kingbolen…":"Sem leitura   /   toque em Conectar";
    text(c,state,600,323,25,light>=128?GOLD:ecu&&n-data.read<10000&&data.read>0?MINT:GOLD,554);
    double volt=data.get(256,n);boolean obd=!Double.isNaN(volt);
    String[] labels={obd?"TENSÃO OBD":"TENSÃO ECU","LÍQUIDO DE ARREF.","TANQUE","CONSUMO","CARGA"};
    String[] units={" V"," °C"," %"," L/h"," %"};
    int[] ids={obd?256:66,5,47,94,4};
    for(int i=0;i<5;i++){
     int x=120+i*240;p.setColor(CARD);c.drawRoundRect(x-114,350,x+114,448,17,17,p);
     text(c,labels[i],x,380,18,MUTE,210);text(c,f(data.get(ids[i],n),i==0||i==3?1:0)+units[i],x,428,39,WHITE,204);
    }
    String msg=status.getText().toString().replace('\n',' ');
    if(msg.contains("VIVA")||msg.contains("lendo de verdade")||msg.contains("lendo sensores")||msg.contains("acelera")||msg.contains("vivo mudando"))
     msg=ecu?"Log mostra as respostas da central.  —  indica ausência de dados.":"Aguardando nova resposta da central…";
    if(msg.length()>88)msg=msg.substring(0,85)+"…";
    text(c,msg.contains("DEMO")&&!running&&!bleConnecting&&!transportReady?"Log registra as respostas.  —  indica ausência de dados.":msg,600,479,20,MUTE,1170);
   }
   c.restore();postInvalidateDelayed(160);
  }
 }
}
