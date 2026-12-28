package br.microtexa.cluster;

import java.util.Locale;
import java.util.concurrent.TimeUnit;

// Each command owns all fragments up to its prompt. A timeout does not free the wire.
final class ElmChannel {
 interface Port {
  boolean alive(int generation);
  boolean write(String command,int generation);
  void trace(String event);
 }
 private final StringBuilder buffer=new StringBuilder();
 private String reply;
 private boolean waiting,drain,overflow;
 private int generation=Integer.MIN_VALUE;

 synchronized void feed(String bytes,int gen,Port port){
  if(gen!=generation)return;
  for(int i=0;i<bytes.length();i++){
   char ch=bytes.charAt(i);
   if(ch!='>'){
    if(buffer.length()<65536)buffer.append(ch);else overflow=true;
    continue;
   }
   String block=overflow?"BUFFER FULL":buffer.toString().trim();
   buffer.setLength(0);overflow=false;
   if(drain){drain=false;port.trace("Fim atrasado > descartado • "+block);}
   else if(waiting&&reply==null){reply=block;}
   else port.trace("Bloco sem consulta descartado • "+block);
   notifyAll();
  }
 }
 synchronized String exchange(String cmd,int gen,int timeout,Port port,boolean headers){
  if(!port.alive(gen))return "";
  if(generation!=gen){
   generation=gen;buffer.setLength(0);waiting=drain=overflow=false;reply=null;
  }
  if(waiting||drain){port.trace("Envio bloqueado aguardando > • "+cmd);return "";}
  reply=null;waiting=true;
  try{
   int retries=0;
   while(!port.write(cmd,gen)){
    if(!cmd.startsWith("AT")||retries>=2||!port.alive(gen)) {port.trace("Escrita recusada • "+cmd);return "";}
    port.trace("Repetindo escrita recusada • "+cmd);
    Thread.sleep(100L*(++retries));
    if(!port.alive(gen))return "";
   }
   long end=System.nanoTime()+TimeUnit.MILLISECONDS.toNanos(timeout);
   while(reply==null&&port.alive(gen)){
    long remaining=end-System.nanoTime();
    if(remaining<=0)break;
    wait(Math.min(150,1+TimeUnit.NANOSECONDS.toMillis(remaining)));
   }
   if(reply==null){
    drain=true;port.trace("Sem > • "+cmd+" • envio suspenso • parcial "+buffer);return "";
   }
   String result=reply;
   port.trace("Fim > • "+cmd+" • "+result.replace('\r',' ').replace('\n',' '));
   if(!headers&&!matches(cmd,result)){
    port.trace("Resposta incompatível descartada • "+cmd);
    return "";
   }
   return result;
  }catch(InterruptedException e){
   drain=true;Thread.currentThread().interrupt();return "";
  }finally{waiting=false;reply=null;}
 }
 synchronized boolean blocked(int gen){return generation==gen&&drain;}
 static String compact(String s){return s.toUpperCase(Locale.US).replaceAll("\\s+","");}
 static String payload(String q,String result){
  String s=compact(result);
  if(s.startsWith(q))s=s.substring(q.length());
  return s;
 }
 static String frame(String q,String result){
  if(!q.matches("(01|10|21)[0-9A-F]{2}"))return "";
  String id=q.substring(2);
  String service=q.substring(0,2);
  String pos=(service.equals("01")?"41":service.equals("10")?"50":"61")+id;
  for(String row:result.split("[\\r\\n]+")){
   String h=compact(row).replace("SEARCHING...","").replace("BUSINIT:...OK","").replace("BUSINIT:OK","");
   if(!h.matches("(?:[0-9A-F]{2})+"))continue;
   if(h.startsWith("7F"+service)&&h.length()==6)return h;
   if((q.equals("010C")&&h.length()!=8)||(q.equals("010D")&&h.length()!=6))continue;
   if(h.startsWith(pos)&&h.length()>=(service.equals("10")?4:6))return h;
  }
  return "";
 }
 static boolean matches(String q,String result){
  String s=payload(q,result);
  if(s.contains("DIAGMODE")||s.equals("?")||s.contains("ERROR")||s.contains("STOPPED"))return true;
  if(q.equals("ATI")||q.equals("ATWS")||q.equals("ATZ"))return s.contains("ELM")||s.contains("STN");
  if(q.equals("ATRV"))return s.matches("[0-9]{1,2}[.,][0-9]+V");
  if(q.equals("ATFI")||q.equals("ATSI"))return s.endsWith("OK")||s.contains("UNABLETOCONNECT");
  if(q.startsWith("AT")&&!q.equals("ATDP")&&!q.equals("ATDPN"))return s.equals("OK");
  if(q.matches("(01|10|21)[0-9A-F]{2}"))
   return !frame(q,result).isEmpty()||s.contains("NODATA")||s.contains("UNABLETOCONNECT")||s.contains("BUSINIT:")&&s.endsWith("FAIL");
  return true;
 }
 static String source7A(String answer){
  for(String row:answer.split("[\\r\\n]+")){
   String h=compact(row);
   if(!h.matches("[89AB][A-F0-9]F17A(?:[A-F0-9]{2}){3,}"))continue;
   int len=Integer.parseInt(h.substring(0,2),16)&63;
   int offset=6;
   if(len==0){len=Integer.parseInt(h.substring(6,8),16);offset=8;}
   int end=offset+len*2;
   if(len<3||(h.length()!=end&&h.length()!=end+2))continue;
   if(h.length()==end+2){
    int sum=0;for(int j=0;j<end;j+=2)sum+=Integer.parseInt(h.substring(j,j+2),16);
    if((sum&255)!=Integer.parseInt(h.substring(end),16))continue;
   }
   String payload=h.substring(offset,end);
   if(payload.startsWith("6180"))return payload;
  }
  return "";
 }
}
