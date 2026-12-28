package br.microtexa.cluster;
public class Check {
 static final Telemetry t=new Telemetry();
 static void sample(String q,String s,int key,double expected){
  t.ingest(q,s,1000);
  if(Math.abs(t.get(key,1000)-expected)>0.0001||Double.isNaN(t.get(key,1000)))throw new AssertionError(q);
 }
 public static void main(String[] args){
  sample("ATRV","ATRV\r12.6V\r>",256,12.6);
  sample("010C","41 0C 0C 80\r>",12,800);
  sample("010D","410D00",13,0);
  sample("0105","41057D",5,85);
  sample("015E","415E0014",94,1);
  sample("0142","414236B0",66,14);
  sample("0101","410183000000",1,131);
  sample("012F","412FFF",47,100);
  sample("0104","410400",4,0);
  assert Double.isNaN(t.get(12,12000));
  t.reset();
  t.ingest("010C","7F 01 11",3000);assert t.ecu==3000&&t.read==0;
  t.ingest("2101","61 01 41 0C 0C 80",4010);assert t.frames.size()==1&&t.read==0;
  t.ingest("010C","410C01",5000);t.ingest("010C","410D42",5000);t.ingest("010C","NO DATA",5000);
  assert Double.isNaN(t.get(12,5000));
  assert t.report().contains("7F 01 11");
  System.out.println("OK");
 }
}
