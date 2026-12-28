package br.microtexa.cluster;
import android.widget.*;
public class MainActivity extends android.app.Activity {
 volatile boolean transportReady,demo,running,bleConnecting,diagBusy;
 volatile int sessionGen;
 TextView status,logV;
 Button btnBle,btnStop,btnSpp,btnTrip,btnEcu,btnLog;
 boolean sondaKwp(int gen){return false;}
 String sendAndWait(String q,int timeout,int gen){return null;}
 boolean sondaOk(String s){return false;}
 void log(String text){}
 void setStatus(String s){}
 volatile boolean renaultLive;
 void checkUpdate(){} void stopAll(){} void startBle(){}
 String sendAndWaitInner(String q,int t,int gen){return null;}
 boolean sessionAlive(int gen){return false;}
 void clearTelemetry(){}
 void startSoundEngine(){}
}
