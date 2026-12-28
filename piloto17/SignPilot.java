import java.security.*;
import java.io.*;
import com.android.apksig.*;
import java.util.Collections;
public class SignPilot {
 public static void main(String[] args)throws Exception{
  KeyStore ks=KeyStore.getInstance("PKCS12");
  char[] pass=System.getenv("PILOT_PASS").trim().toCharArray();
  try(InputStream in=new FileInputStream("private/pilot.p12")){ks.load(in,pass);}
  ApkSigner.SignerConfig signer=new ApkSigner.SignerConfig.Builder("pilot",(PrivateKey)ks.getKey("pilot",pass),Collections.singletonList((java.security.cert.X509Certificate)ks.getCertificate("pilot"))).build();
  File apk=new File("Cluster-Piloto-17.apk");
  new ApkSigner.Builder(Collections.singletonList(signer)).setInputApk(new File("out/base.apk")).setOutputApk(apk).setMinSdkVersion(23).setV1SigningEnabled(true).setV2SigningEnabled(true).setV3SigningEnabled(true).setV4SigningEnabled(false).build().sign();
  ApkVerifier.Result result=new ApkVerifier.Builder(apk).build().verify();
  if(!result.isVerified())throw new Exception(result.getErrors().toString());
  System.out.println("Assinaturas "+result.isVerifiedUsingV1Scheme()+" "+result.isVerifiedUsingV2Scheme()+" "+result.isVerifiedUsingV3Scheme());
 }
}
