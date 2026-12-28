package br.microtexa.cluster;
import java.util.*;
import java.util.regex.*;
final class Telemetry {
 static final int VOLT=256;
 final double[] values=new double[257];
 final long[] seen=new long[257];
 final ArrayDeque<String> lines=new ArrayDeque<>();
 final Map<String,String> frames=new LinkedHashMap<>();
 long adapter,ecu,raw,read;
 int count;
 String reason="";
 synchronized void reset(){Arrays.fill(seen,0);adapter=ecu=raw=read=count=0;reason="";frames.clear();}
 synchronized void newLog(){lines.clear();}
 void put(int k,double v,long now){values[k]=v;seen[k]=now;}
 double get(int k,long now){return seen[k]>0 && now-seen[k]<(k==VOLT?16000:10000)?values[k]:Double.NaN;}
 static final Pattern volts=Pattern.compile("(?:^|[\\r\\n ])(\\d{1,2}[.,]\\d+)V");
 synchronized void ingest(String q,String answer,long now){
  q=q.toUpperCase(Locale.US).trim();
  String s=answer==null?"":answer.toUpperCase(Locale.US).replace(">","").trim();
  if(s.startsWith(q))s=s.substring(q.length()).trim();
  if(lines.size()>=600)lines.removeFirst();
  lines.addLast(now/1000+"  "+q+"   "+(s.isEmpty()?"sem resposta":s.replaceAll("[\\r\\n]+"," ")));
  if(s.isEmpty())return;
  if(s.equals("OK")||s.contains("NO DATA")||s.contains("BUS INIT")||s.contains("ELM327"))adapter=now;
  if(q.equals("ATRV")){
   Matcher m=volts.matcher(s);
   if(m.find()){double v=Double.parseDouble(m.group(1).replace(',','.'));if(v>0&&v<36){put(VOLT,v,now);adapter=now;}}
   return;
  }
  if(!q.matches("(01|21|10)[0-9A-F]{2}"))return;
  String id=q.substring(2),service=q.substring(0,2);
  for(String row:s.split("[\\r\\n]+")){
   String h=row.replace(" ","").replace("SEARCHING...","");
   if(!h.matches("(?:[0-9A-F]{2})+"))continue;
   if(h.startsWith("7F"+service)&&h.length()>=6){
    adapter=ecu=now;reason=h.startsWith("7F0111")?"Modo 01 recusado pela ECU":"ECU respondeu "+h.substring(0,6);continue;
   }
   if(h.equals("50"+id)&&service.equals("10")){adapter=ecu=now;continue;}
   if(service.equals("21")&&h.startsWith("61"+id)&&h.length()>4){
    frames.put(q,h);raw=ecu=adapter=now;count++;continue;
   }
   if(!service.equals("01")||!h.startsWith("41"+id)||h.length()<6)continue;
   if((q.equals("010C")&&h.length()!=8)||(q.equals("010D")&&h.length()!=6))continue;
   int pid=Integer.parseInt(id,16),a=Integer.parseInt(h.substring(4,6),16);
   int ab=h.length()>=8?256*a+Integer.parseInt(h.substring(6,8),16):-1;
   double v;
   switch(pid){
    case 12:case 66:case 94:case 16:case 31:
     if(ab<0)continue;
     v=ab/(pid==12?4.:pid==66?1000.:pid==94?20.:pid==16?100.:1.);break;
    case 13:v=a;break;
    case 1:if(h.length()<12)continue;v=a;break;
    case 5:case 15:v=a-40;break;
    case 4:case 17:case 47:v=a*100./255;break;
    case 0:if(h.length()>=12)ecu=adapter=now;continue;
    default:continue;
   }
   put(pid,v,now);read=ecu=adapter=now;count++;reason="";return;
  }
 }
 synchronized String report(){
  StringBuilder b=new StringBuilder("Cluster 21  •  segundos desde a inicialização do telefone\n");
  for(Map.Entry<String,String> e:frames.entrySet())b.append(e.getKey()+"   "+e.getValue()+"\n");
  for(String line:lines)b.append("\n"+line);
  return b.toString();
 }
}
