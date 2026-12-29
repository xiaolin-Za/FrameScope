package local.calmpad;
public final class UpdateCheckerTest {
 public static void main(String[] args){
  if(UpdateChecker.compare("4.5.0","4.4.1")<=0)throw new AssertionError("new release not newer");
  if(UpdateChecker.compare("v4.5.0","4.4.1")<=0)throw new AssertionError("v prefix");
  if(UpdateChecker.compare("4.4.1","4.4.1")!=0)throw new AssertionError("same version");
  if(UpdateChecker.compare("4.4.1","4.5.0")>=0)throw new AssertionError("older marked newer");
  if(UpdateChecker.compare("4.10.0","4.9.9")<=0)throw new AssertionError("numeric not lexical");
  UpdateChecker.Info info=new UpdateChecker.Info("v4.5.0","4.4.1","4.5.0","test","notes","url","app.apk","apkUrl",123,"");
  if(!info.newer())throw new AssertionError("info newer");System.out.println("PASS update version comparisons");
 }
}
