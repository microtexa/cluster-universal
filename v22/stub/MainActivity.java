package br.microtexa.cluster;
import android.widget.*;
public class MainActivity extends android.app.Activity {
 String[] PIDS;
 volatile boolean transportReady,demo,running,bleConnecting,diagBusy;
 volatile int sessionGen;
 volatile boolean renaultSession,elmReady,diagMode;
 boolean isBusError(String s){return false;}
 boolean sendRaw(String q,int gen){return false;}
 void onRx(String s){}
 void handleResp(String s){}
 boolean initElmSession(int gen){return false;}
 boolean scan21(int gen){return false;}
 void sleepGen(long t,int gen){}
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
