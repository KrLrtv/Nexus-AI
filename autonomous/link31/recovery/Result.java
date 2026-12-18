package app.nexus.recovery;
import android.app.*;
import android.content.*;
import android.content.pm.*;
import android.os.*;
public final class Result extends Activity{
 public void onCreate(Bundle b){
   super.onCreate(b);
   if(b!=null){finish();return;}
   int status=getIntent().getIntExtra(PackageInstaller.EXTRA_STATUS,PackageInstaller.STATUS_FAILURE);
   String msg;
   switch(status){
     case PackageInstaller.STATUS_PENDING_USER_ACTION:
       try{Intent next=getIntent().getParcelableExtra(Intent.EXTRA_INTENT);startActivity(next);finish();return;}
       catch(Exception e){msg="Не удалось открыть подтверждение Android.";break;}
     case PackageInstaller.STATUS_SUCCESS:msg="Установка завершена.";break;
     case PackageInstaller.STATUS_FAILURE_ABORTED:msg="Установка отменена.";break;
     case PackageInstaller.STATUS_FAILURE_STORAGE:msg="Не хватает свободного места.";break;
     case PackageInstaller.STATUS_FAILURE_BLOCKED:msg="Android запретил установку.";break;
     case PackageInstaller.STATUS_FAILURE_CONFLICT:msg="Версия или подпись несовместима.";break;
     default:msg="Пакет отклонён Android. Код "+status;
   }
   new AlertDialog.Builder(this).setTitle("NEXUS Recovery").setMessage(msg).setPositiveButton("Закрыть",null).setOnDismissListener(d->finish()).show();
 }
}
