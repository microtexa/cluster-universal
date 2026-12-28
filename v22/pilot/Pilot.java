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
   summary="Último contato  "+lastRoute+"\nMódulo  "+identity+"\nÚltima negativa  "+lastNegative+"\nAndroid "+Build.VERSION.RELEASE+"  •  "+Build.MODEL+"\nEstado atual  "+status.getText()+
    "\nBluetooth pronto  "+(transportReady?"sim":"não")+"\nTensão OBD  "+f(data.get(256,n),2)+" V    ECU  "+f(data.get(66,n),2)+" V"+
    "\nMotor  "+f(data.get(12,n),0)+" rpm    Velocidade  "+f(data.get(13,n),0)+" km/h"+
    "\nBorboleta  "+f(data.get(17,n),1)+" %"+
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
  if((!probing||renaultLive||q.startsWith("21")&&!q.equals("2180"))&&!headerMode&&now()>=nextVolt&&!diagBusy&&!channel.blocked(gen)&&port.alive(gen)
    &&((q.startsWith("21")&&!q.equals("2180"))||q.startsWith("01")||q.equals("3E00"))){
   ask("ATRV",3000,gen);
  }
  return value;
 }
 String ask(String cmd,int timeout,int gen){
  String q=cmd.toUpperCase(Locale.US).trim();
  int min=q.equals("0100")||q.equals("010C")||q.equals("ATSI")||q.equals("ATFI")?20000:q.startsWith("AT")?3500:6500;
  long t=now();
  LocalObd session=local;
  boolean framed=session!=null&&q.startsWith("01");
  String result=channel.exchange(q,gen,Math.max(timeout,min),port,headerMode||framed);
  if(!port.alive(gen))return "";
  journal.add("Consulta",q+"  →  "+(result.isEmpty()?"sem resposta válida":result.replace('\r',' ').replace('\n',' '))+"  ("+(now()-t)+" ms)");
  if(channel.blocked(gen)){elmReady=false;setStatus("Aguardando > do Kingbolen. Se persistir, pare e reconecte.");return "";}
  if(q.equals("ATRV"))nextVolt=now()+5000;
  if(framed){
   String decoded=session.decode(q,result);
   result=decoded.isEmpty()?(ElmChannel.compact(result).contains("NODATA")?"NO DATA":""):decoded;
  }
  String frame=headerMode?"":ElmChannel.frame(q,result);
  if(frame.startsWith("7F")){
   lastRoute=q+" • "+frame;
   lastNegative=frame.substring(0,6)+(frame.endsWith("11")?" • serviço não suportado":" • resposta negativa");
   log("ECU • "+lastNegative+" • consulta "+q);
  }
  if(q.startsWith("10")||q.startsWith("21")||q.startsWith("01"))log("RX "+q+" • "+(result.isEmpty()?"sem resposta válida":result));
  if(!frame.isEmpty())result=frame;
  if(!result.isEmpty()){
   if(!headerMode)data.ingest(q,result,now());
   if(frame.startsWith("41"))lastRoute=q+" • leitura OBD";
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
 volatile int activeGeneration=Integer.MIN_VALUE;
 volatile String lastRoute="Nenhuma";
 boolean probing;
 int misses;
 @Override boolean isBusError(String reply){
  if(reply==null||reply.trim().isEmpty())return true;
  String s=ElmChannel.compact(reply);
  if(s.equals("NODATA")||s.startsWith("7F01")){
   synchronized(data){return data.read==0||now()-data.read>=10000;}
  }
  return super.isBusError(reply);
 }
 boolean autoProbe(final int gen){
  if(!port.alive(gen)||channel.blocked(gen))return false;
  setStatus("OBD • buscando dados do motor");
  sendAndWait("ATD",3500,gen); // restore the adapter defaults only at the start of a new search
  if(!setup(gen,"ATE0","ATL0","ATS0","ATH0","ATSP0"))return false;
  LiveLink live=new LiveLink();
  LiveLink.Bus bus=new LiveLink.Bus(){
   boolean restored=true;
   public boolean active(){return restored&&port.alive(gen)&&!channel.blocked(gen);}
   public void report(String event){log(event);}
   public String query(String q){return active()?sendAndWait(q,q.startsWith("01")?22000:7000,gen):"";}
   public String headers(String q){
    if(!active()||!setup(gen,"ATH1"))return "";
    headerMode=true;
    try{return query(q);}
    finally{headerMode=false;restored=setup(gen,"ATH0");}
   }
  };
  boolean gauges=live.probe(bus);
  if(!bus.active())return false;
  if(live.contact){
   lastRoute="OBD "+live.protocol+" • "+(live.trigger.isEmpty()?"resposta de dados":live.trigger+" "+live.negative);
   if(!live.source.isEmpty())identity="KWP "+live.source+(live.confirmed?" • identificação confirmada":" • modelo pendente");
   if(gauges){
    renaultLive=false;
    return sondaOk("OBD"+(live.rpm?" • RPM":"")+(live.speed?" • km/h":""));
   }
   if(live.confirmed&&live.source.equals("7A")&&bus.active()){
    renaultSession=true;
    if(scan21(gen)){setStatus("7A • leituras Renault sem conversão");return true;}
    renaultSession=false;
   }
   if(bus.active()){
    setStatus("Módulo respondeu • verificando outros sensores");
    for(String q:new String[]{"0105","0142","0104","0111","012F","015E","0101"}){
     String value=bus.query(q);
     if(!bus.active())return false;
     if(value.startsWith("7F0111"))break;
     synchronized(data){
      if(data.read>0&&now()-data.read<2000)return sondaOk("OBD • sensor "+q);
     }
    }
   }
  }
  return false;
 }
 volatile LocalObd local;
 String[] original;
 boolean localProbe(int gen){
  if(!port.alive(gen)||channel.blocked(gen))return false;
  setStatus("OBD local • identificando sensores");
  sendAndWait("ATD",3500,gen);
  if(!setup(gen,"ATE0","ATL0","ATS0","ATH1","ATAT1","ATSTFF","ATSP0"))return false;
  LocalObd session=new LocalObd();
  local=session;
  boolean success=false;
  try{
   String first=sendAndWait("0100",22000,gen);
   if(!port.alive(gen)||channel.blocked(gen))return false;
   if(first.startsWith("7F")){
    log("OBD local • modo 01 recusado • "+sendAndWait("ATDPN",3500,gen));return false;
   }
   for(int group:new int[]{32,64}){
    if(!session.supported(group)||!port.alive(gen)||channel.blocked(gen))break;
    sendAndWait(group==32?"0120":"0140",7000,gen);
   }
   boolean read=false;
   for(int pid:new int[]{12,17,66,13,5,4,47,15,1,16,31,94}){
    if(!port.alive(gen)||channel.blocked(gen))return false;
    if(!session.possible(pid))continue;
    if(pid!=12&&pid!=17&&pid!=66&&pid!=13&&(read||!session.supported(pid)))continue;
    String value=sendAndWait(String.format(Locale.US,"01%02X",pid),22000,gen);
    if(value.startsWith("41"))read=true;
    if(!read&&(value.startsWith("7F0111")))break;
   }
   String[] plan=session.schedule();
   if(!read||plan.length==0||!port.alive(gen)||channel.blocked(gen))return false;
   for(int i=0;i<PIDS.length;i++)PIDS[i]=plan[i%plan.length];
   log("OBD local • origem "+session.source()+" • ciclo "+java.util.Arrays.toString(PIDS));
   identity="OBD • origem "+session.source();
   renaultLive=false;
   success=sondaOk(identity);
   return success;
  }finally{
   if(!success){
    local=null;
    System.arraycopy(original,0,PIDS,0,PIDS.length);
    if(port.alive(gen)&&!channel.blocked(gen))setup(gen,"ATE0","ATH0");
   }
  }
 }
 @Override boolean initElmSession(int gen){
  local=null;
  if(original==null)original=PIDS.clone();
  else System.arraycopy(original,0,PIDS,0,PIDS.length);
  elmReady=false;renaultSession=false;renaultLive=false;diagMode=false;
  if(channel.blocked(gen)){setStatus("Sem > do Kingbolen • pare e reconecte se persistir");return false;}
  if(gen!=activeGeneration){
   activeGeneration=gen;identity="Sem identificação";lastNegative="Nenhuma";lastRoute="Nenhuma";misses=0;
  }
  boolean ready;
  probing=true;
  try{ready=sondaKwp(gen);}finally{probing=false;}
  if(ready)misses=0;
  else if(port.alive(gen)&&!channel.blocked(gen)){
   misses=Math.min(4,misses+1);
   setStatus("Sem dados do motor • Bluetooth ativo • aguardando nova tentativa");
   for(int i=0;i<misses&&port.alive(gen)&&!channel.blocked(gen);i++){
    sendAndWait("ATRV",3500,gen);sleepGen(2500,gen);
   }
  }
  if(!port.alive(gen))return false;
  elmReady=ready&&!channel.blocked(gen);
  if(!elmReady&&!channel.blocked(gen))setStatus("Sem leitura de sensores • consulte o relatório");
  return elmReady;
 }
 @Override boolean sondaKwp(int gen){
  if(!port.alive(gen)||channel.blocked(gen))return false;
  String id=sendAndWait("ATI",4500,gen);
  if(!ElmChannel.compact(id).contains("ELM")){
   setStatus("Adaptador sem identificação ELM • feche o Ediag e reconecte");return false;
  }
  sendAndWait("ATRV",3500,gen);
  if(autoProbe(gen))return true;
  if(localProbe(gen))return true;
  if(!port.alive(gen)||channel.blocked(gen))return false;
  sendAndWait("ATRV",3500,gen);
  for(String proto:new String[]{"4","5"}){
   if(!port.alive(gen)||channel.blocked(gen))return false;
   setStatus("KWP "+proto+" • identificando módulo 7A");
   if(!setup(gen,"ATE0","ATL0","ATS0","ATH0","ATSP"+proto,"ATSH817AF1"))continue;
   for(String cmd:new String[]{"ATAL","ATAT0","ATSTFF","ATIB10","ATSW96","ATWM817AF13E"}){
    if(!port.alive(gen)||channel.blocked(gen))return false;
    sendAndWait(cmd,3500,gen);
   }
   if(proto.equals("4")&&!setup(gen,"ATIIA7A"))continue;
   sleepGen(1100,gen);
   String init=sendAndWait(proto.equals("5")?"ATFI":"ATSI",20000,gen);
   String status=ElmChannel.compact(init);
   if(!status.endsWith("OK")||status.contains("ERROR"))continue;
   sleepGen(120,gen);
   sendAndWait("ATAT1",3500,gen);
   boolean verified=false;
   for(String session:new String[]{"10C0","10A0"}){
    if(!port.alive(gen)||channel.blocked(gen))return false;
    String ack=sendAndWait(session,7000,gen);
    String ident=sendAndWait("2180",7000,gen);
    if(!ident.startsWith("6180")||ident.length()<8){
     log("KWP "+proto+" • "+session+" • identificação ausente");
     if(ack.startsWith("50")&&readGauges(gen,"KWP "+proto))return true;
     continue;
    }
    String source="";
    if(setup(gen,"ATH1")){
     headerMode=true;
     try{source=ElmChannel.source7A(sendAndWait("2180",7000,gen));}
     finally{headerMode=false;}
    }
    if(!setup(gen,"ATH0"))return false;
    verified=source.equals(ident);
    identity=verified?"KWP "+proto+" • origem 7A confirmada • modelo pendente":"6180 recebido • origem não confirmada";
    log(identity+" • "+ident);
    break;
   }
   if(readGauges(gen,"KWP "+proto))return true;
   if(verified&&port.alive(gen)&&!channel.blocked(gen)){
    renaultSession=true;
    if(scan21(gen)){setStatus("7A • quadros Renault sem conversão");return true;}
    renaultSession=false;
   }
  }
  if(!port.alive(gen)||channel.blocked(gen))return false;
  return false;
 }
 boolean readGauges(int gen,String route){
  if(!port.alive(gen)||channel.blocked(gen))return false;
  String rpm=sendAndWait("010C",7000,gen);
  if(!port.alive(gen)||channel.blocked(gen))return false;
  String speed=sendAndWait("010D",7000,gen);
  boolean r=rpm.matches("410C[0-9A-F]{4}"),s=speed.matches("410D[0-9A-F]{2}");
  log(route+" • RPM "+(r?"ok":"indisponível")+" • km/h "+(s?"ok":"indisponível"));
  if(!(r||s)||channel.blocked(gen)||!port.alive(gen))return false;
  renaultLive=false;
  return sondaOk(route+(r?" • RPM":"")+(s?" • km/h":""));
 }
 int dashboardStyle;
 final String[] styles={"Clássico  •  dois mostradores circulares","Horizonte  •  escalas horizontais","Esportivo  •  arcos segmentados","Heritage  •  instrumentos marfim","Prisma  •  barras digitais","Clio 2002  •  instrumentos brancos"};
 void chooseDashboard(){
  new AlertDialog.Builder(this).setTitle("Painéis do Clio").setSingleChoiceItems(styles,dashboardStyle,(dialog,index)->{
   dashboardStyle=index;getSharedPreferences("cluster20",0).edit().putInt("style",index).apply();
   modern.invalidate();dialog.dismiss();
  }).setNegativeButton("Voltar",null).setNeutralButton("Ver abertura",(d,i)->opening()).show();
 }
 void opening(){
  if(Build.VERSION.SDK_INT<28||!android.animation.ValueAnimator.areAnimatorsEnabled())return;
  FrameLayout layer=new FrameLayout(this);layer.setBackgroundColor(0xff02050d);
  ImageView intro=new ImageView(this),clio=new ImageView(this);
  try(java.io.InputStream file=getAssets().open("clio_lateral.png")){
   android.graphics.drawable.Drawable cover=ImageDecoder.decodeDrawable(ImageDecoder.createSource(getAssets(),"drive.webp"));
   intro.setImageDrawable(cover);
   if(cover instanceof android.graphics.drawable.AnimatedImageDrawable){
    android.graphics.drawable.AnimatedImageDrawable movie=(android.graphics.drawable.AnimatedImageDrawable)cover;
    movie.setRepeatCount(0);movie.start();
   }
   clio.setImageBitmap(BitmapFactory.decodeStream(file));
  }catch(Exception e){return;}
  layer.addView(intro,-1,-1);
  clio.setAlpha(0f);layer.addView(clio,new FrameLayout.LayoutParams(dp(243),dp(91),Gravity.BOTTOM|Gravity.CENTER_HORIZONTAL));
  TextView skip=new TextView(this);skip.setText("Pular  ›");skip.setTextColor(WHITE);skip.setGravity(Gravity.CENTER);
  layer.addView(skip,new FrameLayout.LayoutParams(dp(82),dp(48),Gravity.TOP|Gravity.END));
  ViewGroup root=findViewById(android.R.id.content);root.addView(layer,-1,-1);
  Runnable dismiss=()->{if(layer.getParent()==root){root.removeView(layer);intro.setImageDrawable(null);}};
  layer.setOnClickListener(v->dismiss.run());
  clio.animate().alpha(1).setStartDelay(1950).setDuration(450).start();
  layer.postDelayed(()->layer.animate().alpha(0).setDuration(280).withEndAction(dismiss).start(),4200);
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
  dashboardStyle=getSharedPreferences("cluster20",0).getInt("style",0);
  btnLog.setOnClickListener(v->logPage());
  ViewGroup host=findViewById(android.R.id.content);
  legacy=host.getChildAt(0);
  LinearLayout layout=column();modern=layout;
  layout.addView(new Board(),new LinearLayout.LayoutParams(-1,0,1));
  LinearLayout bar=new LinearLayout(this);layout.addView(bar,-1,dp(48));
  action(bar,"Conectar",true,v->{if(transportReady||bleConnecting){note("Conexão em andamento. Use Parar antes de reconectar.");return;}btnBle.performClick();});
  action(bar,"Parar",false,v->btnStop.performClick());
  action(bar,"Painéis",false,v->chooseDashboard());
  action(bar,"Sensores",false,v->details());
  action(bar,"Salvar log",false,v->exportLog(false));
  action(bar,"Log",false,v->logPage());
  action(bar,"Mais",false,v->more());
  action(bar,"Atualizar",false,v->checkUpdate());
  setContentView(layout);
  if(b==null)opening();
 }
 View legacy,modern;
 boolean classic;
 void more(){
  new AlertDialog.Builder(this).setTitle("Cluster Universal 22").setItems(new String[]{"Computador de bordo","Diagnóstico da ECU","Bluetooth clássico (SPP)","Painel anterior e ajustes","Cancelar"},(dlg,i)->{
   if(i==0)btnTrip.performClick();
   if(i==1)btnEcu.performClick();
   if(i==2)btnSpp.performClick();
   if(i==3){
    classic=true;setContentView(legacy);
    Toast.makeText(this,"Use Voltar para retornar ao painel 22",Toast.LENGTH_LONG).show();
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
 String detailsText(){
  long n=now();String s;
  synchronized(data){
   double rate=data.get(94,n),speed=data.get(13,n);
   s=identity+"\nMotor    "+f(data.get(12,n),0)+" rpm    •    "+f(data.get(13,n),0)+" km/h\nÚltima negativa    "+lastNegative+"\nInjeção (MIL)    "+mil(n)+"\nTensão da ECU    "+f(data.get(66,n),2)+" V\nTensão OBD    "+f(data.get(256,n),2)+" V\nCarga    "+f(data.get(4,n),0)+" %\nBorboleta    "+f(data.get(17,n),0)+" %\nAr admitido    "+f(data.get(15,n),0)+" °C\nFluxo de ar    "+f(data.get(16,n),1)+" g/s\nMotor ligado    "+f(data.get(31,n),0)+" s\nConsumo    "+f(rate>0&&speed>0?speed/rate:Double.NaN,1)+" km/L\n\nFarol, pisca, portas e cinto sem mapeamento confirmado.\n— indica leitura indisponível.";
  }
  return s;
 }
 void details(){
  AlertDialog dialog=new AlertDialog.Builder(this).setTitle("Sensores • ao vivo").setMessage(detailsText()).setPositiveButton("Fechar",null).show();
  Handler h=new Handler(Looper.getMainLooper());
  Runnable tick=new Runnable(){public void run(){
   if(!dialog.isShowing()||isDestroyed())return;
   dialog.setMessage(detailsText());h.postDelayed(this,300);
  }};
  dialog.setOnDismissListener(d->h.removeCallbacks(tick));h.postDelayed(tick,300);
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
  final Path needle=new Path();
  final class Pointer{
   double from=Double.NaN,target=Double.NaN;
   long started;
   double position(long now){
    double t=Math.min(1d,Math.max(0d,(now-started)/180d));
    if(t>=1||from==target)return target;
    moving=true;
    return from+(target-from)*t*(2-t);
   }
   double update(double value,long now){
    if(Double.isNaN(value)||Double.isNaN(target)){
     from=target=value;
    }else if(target!=value){
     from=position(now);target=value;started=now;
    }
    return position(now);
   }
  }
  final Pointer speedHand=new Pointer(),rpmHand=new Pointer();
  boolean moving;
  void horizon(Canvas c,float y,double value,int max,int color,Pointer hand,long now){
   boolean speed=max==220;
   double shown=hand.update(value,now);
   boolean live=!Double.isNaN(shown);
   c.save();c.translate(0,y);
   p.setStyle(Paint.Style.FILL);p.setColor(0xff112c43);
   c.drawRoundRect(6,0,681,134,22,22,p);
   text(c,f(value,0),108,82,76,WHITE,176);
   String unit=speed?"km/h":"rpm";
   text(c,live?unit:unit+"  •  sem leitura",108,114,20,live?color:MUTE,175);
   text(c,speed?"VELOCIDADE":"ROTAÇÃO",303,32,18,MUTE,174);
   float start=226,end=650,tip=start+(end-start)*(float)Math.min(1,Math.max(0,shown/max));
   p.setColor(0xff294a61);c.drawRoundRect(start,62,end,75,5,5,p);
   if(live){
    p.setColor(color);c.drawRoundRect(start,62,tip,75,5,5,p);
    p.setColor(WHITE);needle.rewind();needle.moveTo(tip-9,43);needle.lineTo(tip+9,43);
    needle.lineTo(tip,61);needle.close();c.drawPath(needle,p);
    c.drawRoundRect(tip-2,60,tip+2,78,2,2,p);
   }
   int count=speed?22:16;
   for(int i=0;i<=count;i++){
    float x=start+(end-start)*i/count;
    boolean mark=i%4==0||i==count;
    p.setColor(MUTE);c.drawRect(x-1,80,x+1,mark?91:85,p);
    if(mark)text(c,Integer.toString(i*max/count),x,115,18,MUTE,36);
   }
   c.restore();
  }
  void sport(Canvas c,float center,double value,int max,int col,Pointer hand,long now){
   boolean speed=max==220;
   double shown=hand.update(value,now);
   boolean live=!Double.isNaN(shown);
   c.save();c.translate(center,239);
   arc(c,158,180,180,2,0xff624250);
   int count=speed?44:40;
   float step=180f/count;
   float progress=live?(float)Math.min(1,Math.max(0,shown/max))*180:0;
   for(int i=0;i<count;i++){
    float start=i*step;
    arc(c,142,180+start+.7f,step-1.4f,9,0xff413343);
    if(progress>start+1.4f)arc(c,142,180+start+.7f,Math.min(progress-start-1.4f,step-1.4f),9,col);
   }
   for(int i=0;i<=count;i++){
    float deg=180+i*step;
    boolean major=i%(speed?4:5)==0;
    arc(c,126,deg,.15f,major?5:2,MUTE);
    if(major){
     double theta=Math.toRadians(deg);
     text(c,Integer.toString(max*i/count),108*(float)Math.cos(theta),108*(float)Math.sin(theta)+5,17,WHITE, speed?29:42);
    }
   }
   if(live){
    c.save();c.rotate(180+progress);p.setStyle(Paint.Style.FILL);p.setColor(col);
    needle.rewind();needle.moveTo(-10,-5);needle.lineTo(151,0);needle.lineTo(-10,5);needle.close();c.drawPath(needle,p);
    p.setColor(WHITE);c.drawCircle(145,0,4,p);c.restore();
    p.setColor(col);c.drawCircle(0,0,11,p);p.setColor(BG);c.drawCircle(0,0,5,p);
   }
   String unit=speed?"km/h":"rpm";
   text(c,f(value,0),0,70,65,WHITE,190);
   text(c,live?unit:unit+"  •  sem leitura",0,97,20,live?col:MUTE,200);
   c.restore();
  }
  void dial(Canvas c,float x,double value,int max,String unit,int col,Pointer hand,long now){
   c.save();c.translate(x,208);
   double shown=hand.update(value,now);
   boolean valid=!Double.isNaN(shown);
   arc(c,120,145,250,9,0xff243850);
   int divisions=max==220?44:40;
   for(int i=0;i<=divisions;i++){
    float deg=145+i*250f/divisions;
    boolean major=i%(max==220?4:5)==0;
    arc(c,major?103:106,deg,.2f,major?5:2,MUTE);
    if(major){
     double rad=Math.toRadians(deg);
     text(c,Integer.toString(i*max/divisions),84*(float)Math.cos(rad),84*(float)Math.sin(rad)+6,17,MUTE,33);
    }
   }
   if(valid){
    float a=(float)Math.min(Math.max(shown/max,0),1)*250;
    if(a>0)arc(c,120,145,a,9,col);
    c.save();c.rotate(a+145);
    needle.rewind();needle.moveTo(-17,-4);needle.lineTo(0,-6);needle.lineTo(117,0);
    needle.lineTo(0,6);needle.lineTo(-17,4);needle.close();
    p.setStyle(Paint.Style.FILL);p.setColor(col);c.drawPath(needle,p);
    p.setColor(WHITE);c.drawCircle(120,0,4,p);c.restore();
    p.setColor(col);c.drawCircle(0,0,13,p);p.setColor(BG);c.drawCircle(0,0,7,p);
   }
   text(c,f(value,0),0,104,58,WHITE,154);
   text(c,valid?unit:unit+"  •  sem leitura",0,131,valid?23:18,valid?col:MUTE,192);
   c.restore();
  }
  final Pointer clioFuelHand=new Pointer(),clioHeatHand=new Pointer();
  void clioOriginal(Canvas c,long n){
   c.save();c.clipRect(0,54,1200,294);
   p.setStyle(Paint.Style.FILL);p.setColor(0xff273444);
   c.drawRoundRect(13,74,1187,277,104,104,p);
   p.setColor(0xff101b29);c.drawRoundRect(23,82,1177,269,95,95,p);
   double rpm=data.get(12,n),speed=data.get(13,n);
   clioDial(c,175,rpm,rpmHand.update(rpm,n),true);
   clioDial(c,1025,speed,speedHand.update(speed,n),false);
   double fuel=data.get(47,n),heat=data.get(5,n);
   clioAux(c,373,fuel,clioFuelHand.update(fuel,n),true);
   clioAux(c,827,heat,clioHeatHand.update(heat,n),false);
   Bitmap image=car[Math.round(angle)%8];
   p.setStyle(Paint.Style.FILL);p.setColor(0xff050d16);c.drawOval(464,221,736,238,p);
   if(image!=null){
    float ratio=Math.min(308f/image.getWidth(),148f/image.getHeight());
    float w=image.getWidth()*ratio*.5f,h=image.getHeight()*ratio*.5f;
    p.setColor(WHITE);c.drawBitmap(image,null,new RectF(600-w,158-h,600+w,158+h),p);
   }
   text(c,"CLIO SEDAN    •    360°",600,257,19,WHITE,267);
   c.restore();
  }
  void clioDial(Canvas c,float x,double value,double shown,boolean rpm){
   c.save();c.translate(x,174);
   int ink=0xff24303c,red=0xffcb2435;
   p.setStyle(Paint.Style.FILL);p.setColor(0xff76818e);c.drawCircle(0,0,118,p);
   p.setColor(0xff293440);c.drawCircle(0,0,115,p);
   p.setColor(0xfff5f7f5);c.drawCircle(0,0,110,p);
   int ticks=rpm?32:44;
   for(int i=0;i<=ticks;i++){
    float a=151+238f*i/ticks;
    boolean major=i%4==0;
    c.save();c.rotate(a);p.setColor(ink);p.setStrokeWidth(major?3.5f:1.5f);
    c.drawLine(major?89:96,0,103,0,p);c.restore();
    if(major){
     double rad=Math.toRadians(a);
     text(c,Integer.toString((i/4)*(rpm?10:20)),73*(float)Math.cos(rad),73*(float)Math.sin(rad)+5,15,ink,28);
    }
   }
   text(c,rpm?"×100":"km/h",0,-34,16,ink,63);
   if(!Double.isNaN(shown)){
    c.save();c.rotate(151+238f*(float)Math.max(0,Math.min(1,shown/(rpm?8000.:220.))));
    needle.rewind();needle.moveTo(-18,-3);needle.lineTo(0,-5);needle.lineTo(101,0);
    needle.lineTo(0,5);needle.lineTo(-18,3);needle.close();
    p.setStyle(Paint.Style.FILL);p.setColor(red);c.drawPath(needle,p);c.restore();
   }
   p.setStyle(Paint.Style.FILL);p.setColor(ink);c.drawCircle(0,0,13,p);
   p.setColor(0xff495463);c.drawCircle(0,0,8,p);
   p.setColor(0xff131a21);c.drawRoundRect(-51,49,51,91,6,6,p);
   text(c,f(value,0),0,82,34,0xffff7470,94);
   c.restore();
  }
  void clioAux(Canvas c,float x,double value,double shown,boolean fuel){
   c.save();c.translate(x,155);
   int ink=0xff253341;
   p.setStyle(Paint.Style.FILL);p.setColor(0xffbac3cf);c.drawCircle(0,0,61,p);
   p.setColor(0xfff5f7f5);c.drawCircle(0,0,58,p);
   for(int i=0;i<=8;i++){
    c.save();c.rotate(195+16.875f*i);p.setColor(ink);p.setStrokeWidth(i%4==0?3:1.6f);
    c.drawLine(i%4==0?39:44,0,52,0,p);c.restore();
   }
   if(!Double.isNaN(shown)){
    double ratio=fuel?shown/100.:(shown-40.)/90.;
    c.save();c.rotate(195+135f*(float)Math.min(1,Math.max(0,ratio)));
    p.setColor(0xffcb2435);p.setStrokeWidth(4);c.drawLine(0,0,48,0,p);c.restore();
   }
   p.setStyle(Paint.Style.FILL);p.setColor(ink);c.drawCircle(0,0,7,p);
   text(c,f(value,0)+(fuel?" %":" °C"),0,32,21,ink,85);
   text(c,fuel?"TANQUE":"MOTOR",0,89,17,MUTE,119);
   c.restore();
  }
  void extraModels(Canvas c,long n,int style){
   c.save();
   c.clipRect(0,55,1200,292);
   double speed=data.get(13,n),rpm=data.get(12,n);
   double s=speedHand.update(speed,n),r=rpmHand.update(rpm,n);
   boolean heritage=style==3;
   float cx=heritage?600:240;
   p.setStyle(Paint.Style.FILL);
   if(heritage){
    heritageGauge(c,200,speed,s,220,"km/h");
    heritageGauge(c,1000,rpm,r,8000,"rpm");
    p.setColor(0x302391ac);
    c.drawOval(420,228,780,252,p);
   }else{
    p.setColor(0xff102a3f);c.drawRoundRect(12,60,468,286,24,24,p);
    p.setColor(0xff183b51);c.drawOval(36,218,444,249,p);
    prismScale(c,60,speed,s,220,"km/h",0xff50ddff);
    prismScale(c,178,rpm,r,8000,"rpm",0xffc6abff);
   }
   Bitmap carImage=car[Math.round(angle)%8];
   if(carImage!=null){
    float factor=Math.min((heritage?408f:421f)/carImage.getWidth(),183f/carImage.getHeight());
    float w=carImage.getWidth()*factor*.5f,h=carImage.getHeight()*factor*.5f;
    p.setColor(WHITE);
    c.drawBitmap(carImage,null,new RectF(cx-w,155-h,cx+w,155+h),p);
   }
   text(c,"360°    •    Arraste para girar",cx,274,20,heritage?0xffeedcc1:MUTE,380);
   c.restore();
  }
  void heritageGauge(Canvas c,float center,double value,double handValue,int max,String unit){
   c.save();c.translate(center,227);
   int ivory=0xfff7e7c6,ink=0xff172536,red=0xffbb3923;
   boolean ok=!Double.isNaN(handValue);
   p.setStyle(Paint.Style.FILL);p.setColor(0xffb49e79);
   c.drawRoundRect(-178,-166,178,59,21,21,p);
   p.setColor(ivory);c.drawRoundRect(-174,-162,174,55,18,18,p);
   arc(c,148,188,164,2,ink);
   int marks=max==220?11:8;
   for(int i=0;i<=marks*4;i++){
    float deg=188+164f*i/(marks*4);
    boolean major=i%4==0;
    c.save();c.rotate(deg);p.setColor(ink);p.setStrokeWidth(major?4:2);
    c.drawLine(major?130:138,0,145,0,p);c.restore();
    if(major){
     double theta=Math.toRadians(deg);
     String label=Integer.toString(max==220?i*5:i/4);
     text(c,label,113*(float)Math.cos(theta),113*(float)Math.sin(theta)+6,17,ink,29);
    }
   }
   if(ok){
    c.save();c.rotate(188+164f*(float)Math.min(1,Math.max(0,handValue/max)));
    p.setColor(red);p.setStrokeCap(Paint.Cap.ROUND);p.setStrokeWidth(5);
    c.drawLine(-10,0,141,0,p);c.restore();
   }
   p.setStyle(Paint.Style.FILL);p.setColor(ink);c.drawCircle(0,0,11,p);
   p.setColor(ok?red:ivory);c.drawCircle(0,0,5,p);
   text(c,f(value,0),-44,44,35,ink,128);
   text(c,unit,61,42,19,ink,90);
   if(max==8000)text(c,"× 1000",131,2,13,ink,58);
   c.restore();
  }
  void prismScale(Canvas c,float y,double value,double handValue,int max,String unit,int accent){
   boolean ok=!Double.isNaN(handValue);
   float frac=ok?(float)Math.min(1,Math.max(0,handValue/max)):0;
   c.save();c.translate(482,y);
   p.setStyle(Paint.Style.FILL);p.setColor(0xff131f35);c.drawRoundRect(0,0,706,108,18,18,p);
   text(c,f(value,0),99,65,58,WHITE,174);
   text(c,unit,99,92,21,ok?accent:MUTE,175);
   int steps=max==220?44:40;
   float length=462f;
   for(int i=0;i<steps;i++){
    float x=210+i*length/steps;
    p.setColor(i<frac*steps?accent:0xff334966);
    c.drawRoundRect(x,35,x+length/steps-3,66,2,2,p);
   }
   if(ok){
    float x=210+frac*length;
    p.setColor(WHITE);c.drawRoundRect(x-2,20,x+2,72,2,2,p);c.drawCircle(x,20,5,p);
   }
   for(int i=0;i<5;i++)text(c,Integer.toString(i*max/4),210+i*length/4,94,18,MUTE,62);
   c.restore();
  }

  protected void onDraw(Canvas c){
   boolean wide=dashboardStyle==1,sporty=dashboardStyle==2;
   if(wide||sporty)c.drawColor(wide?0xff071c30:0xff170f19);
   float scale=Math.min(getWidth()/1200f,getHeight()/492f);c.save();c.translate((getWidth()-1200*scale)/2,(getHeight()-492*scale)/2);c.scale(scale,scale);
   long n=now();synchronized(data){
    boolean ecu=data.ecu>0&&n-data.ecu<10000,adapter=data.adapter>0&&n-data.adapter<16000;
    text(c,"MICROTEXA    /    CLIO  02",172,35,25,WHITE,330);
    text(c,transportReady?"●  Bluetooth":"○  Bluetooth",655,35,22,transportReady?MINT:MUTE,165);
    text(c,adapter?"●  Kingbolen":"○  Kingbolen",864,35,22,adapter?MINT:MUTE,180);
    boolean live=data.read>0&&n-data.read<10000;
    text(c,live?"●  ECU lendo":ecu?"●  Resposta":"○  ECU",1082,35,22,live?MINT:ecu?GOLD:MUTE,195);
    moving=false;
    float carX=wide?943:sporty?221:600;
    if(dashboardStyle==5){clioOriginal(c,n);}else if(dashboardStyle>=3){extraModels(c,n,dashboardStyle);}else{
    float carW=wide?462:sporty?400:465;
    double speed=data.get(13,n),rpm=data.get(12,n);
    if(wide){
     horizon(c,56,speed,220,0xff67ecff,speedHand,n);
     horizon(c,201,rpm,8000,0xffb3a1ff,rpmHand,n);
    }else if(sporty){
     sport(c,633,speed,220,0xffffaa43,speedHand,n);
     sport(c,1010,rpm,8000,0xffff5466,rpmHand,n);
    }else{
     dial(c,182,speed,220,"km/h",MINT,speedHand,n);
     dial(c,1018,rpm,8000,"rpm",GOLD,rpmHand,n);
    }
    Bitmap b=car[Math.round(angle)%8];
    if(b!=null){float r=Math.min(carW/b.getWidth(),186f/b.getHeight());float w=r*b.getWidth()/2,h=r*b.getHeight()/2;
     p.setColor(WHITE);c.drawBitmap(b,null,new RectF(carX-w,163-h,carX+w,163+h),p);}
    text(c,"360°    •    Arraste para girar",carX,282,21,MUTE,carW);
    }
    double light=data.get(1,n);
    double motor=data.get(12,n);
    String state=light>=128?"Injeção  •  "+mil(n):motor>0?"Motor em rotação   •   "+f(motor,0)+" rpm":motor==0?"ECU   •   0 rpm":live?"Sensores ativos • sem RPM":ecu&&n-data.raw<10000&&data.raw>0?"Renault 21xx   /   "+data.frames.size()+" quadros sem conversão":ecu&&!data.reason.isEmpty()?data.reason:adapter?"Kingbolen ativo • sem RPM":transportReady?"Bluetooth ativo   /   aguardando adaptador":bleConnecting?"Buscando Kingbolen…":"Sem leitura   /   toque em Conectar";
    text(c,state,carX,323,25,light>=128?GOLD:ecu&&n-data.read<10000&&data.read>0?MINT:GOLD,wide?462:sporty?400:554);
    double volt=data.get(256,n);boolean obd=!Double.isNaN(volt);
    String[] labels={obd?"TENSÃO OBD":"TENSÃO ECU","LÍQUIDO DE ARREF.","TANQUE","CONSUMO","CARGA"};
    String[] units={" V"," °C"," %"," L/h"," %"};
    int[] ids={obd?256:66,5,47,94,4};
    for(int i=0;i<5;i++){
     int x=120+i*240;p.setColor(wide?0xff112c43:sporty?0xff2b1e2b:CARD);
     float radius=sporty?5:17;c.drawRoundRect(x-114,350,x+114,448,radius,radius,p);
     if(sporty){p.setColor(0xffff5466);c.drawRect(x-114,350,x-110,448,p);}
     text(c,labels[i],x,380,18,MUTE,210);text(c,f(data.get(ids[i],n),i==0||i==3?1:0)+units[i],x,428,39,WHITE,204);
    }
    String msg=status.getText().toString().replace('\n',' ');
    if(msg.contains("VIVA")||msg.contains("lendo de verdade")||msg.contains("lendo sensores")||msg.contains("acelera")||msg.contains("vivo mudando"))
     msg=ecu?"Log mostra as respostas da central.  —  indica ausência de dados.":"Aguardando nova resposta da central…";
    if(msg.length()>88)msg=msg.substring(0,85)+"…";
    text(c,msg.contains("DEMO")&&!running&&!bleConnecting&&!transportReady?"Log registra as respostas.  —  indica ausência de dados.":msg,600,479,20,MUTE,1170);
   }
   c.restore();if(moving)postInvalidateOnAnimation();else postInvalidateDelayed(90);
  }
 }
}
