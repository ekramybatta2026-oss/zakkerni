package fake;
import android.app.*;import android.content.*;import android.net.Uri;import android.os.*;import android.util.Log;import java.util.*;import java.io.*;
public class R extends Activity { public void onCreate(Bundle b){ super.onCreate(b); Intent i=getIntent(); String me=getPackageName();
 Log.i("SHOTR",me+" type="+i.getType()+" clip="+(i.getClipData()==null?0:i.getClipData().getItemCount())+" text="+i.getStringExtra("android.intent.extra.TEXT"));
 ArrayList<Uri> l=i.getParcelableArrayListExtra(Intent.EXTRA_STREAM); if(l!=null)for(Uri u:l){ try{ InputStream s=getContentResolver().openInputStream(u); int n=0,k;byte[] q=new byte[8192];while((k=s.read(q))>0)n+=k;
 android.database.Cursor c=getContentResolver().query(u,null,null,null,null);c.moveToFirst();
 Log.i("SHOTR",me+" "+u+" -> "+getContentResolver().getType(u)+" bytes="+n+" name="+c.getString(c.getColumnIndex("_display_name"))); }catch(Exception e){Log.i("SHOTR",me+" "+u+" ERR "+e);} } } }
