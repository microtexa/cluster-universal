package br.microtexa.cluster;
public class LocalTest {
 public static void main(String[] args){
  LocalObd a=new LocalObd();
  assert a.decode("0100","0100\rSEARCHING...\r86 F1 7A 41 00 00 18 80 01").equals("410000188001");
  assert a.supported(12)&&a.supported(13)&&a.supported(17)&&!a.possible(5)&&a.possible(66);
  assert a.decode("0120","86F17A412000000001").startsWith("4120");
  assert a.decode("0140","86F17A414040000000").startsWith("4140");
  assert a.supported(66)&&!a.possible(94)&&a.schedule().length==6;
  Telemetry t=new Telemetry();
  String[] queries={"010C","0111","0142","010D"};
  String[] replies={"84F17A410C0C80","83F17A411180","84F17A414232C8","83F17A410D00"};
  for(int i=0;i<4;i++)t.ingest(queries[i],a.decode(queries[i],replies[i]),150);
  assert t.get(12,151)==800&&t.get(17,151)>50&&t.get(66,151)==13&&t.get(13,151)==0;
  assert a.decode("010C","84F17B410C0C80").isEmpty();
  assert a.decode("010C","84F17A410C0C8000").isEmpty();
  assert a.decode("010C","84F17A410C0C").isEmpty();
  assert a.decode("010C","83F17A7F0111").equals("7F0111");
  assert a.decode("010D","84F17A410C0C80").isEmpty();
  assert new LocalObd().decode("010D","486B10410D20").equals("410D20");
  assert new LocalObd().decode("010D","7E803410D00\r7E903410D00").isEmpty();
  assert new LocalObd().decode("010D","7E803410D00").equals("410D00");
  System.out.println("LocalTest OK");
 }
}
