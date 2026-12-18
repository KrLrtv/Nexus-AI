package app.nexus.lab;

import android.content.*;
import android.database.*;
import android.net.Uri;
import android.os.ParcelFileDescriptor;
import android.provider.OpenableColumns;
import java.io.*;

public final class ApkProvider extends ContentProvider {
    static final String TYPE="application/vnd.android.package-archive";
    static final Uri URI=Uri.parse("content://app.nexus.lab.install/signed.apk");
    static File file(Context c){return new File(c.getCacheDir(),"signed.apk");}
    @Override public boolean onCreate(){return true;}
    @Override public String getType(Uri u){return URI.equals(u)?TYPE:null;}
    @Override public ParcelFileDescriptor openFile(Uri uri,String mode)throws FileNotFoundException{
        if(!URI.equals(uri)||!"r".equals(mode))throw new FileNotFoundException();
        return ParcelFileDescriptor.open(file(getContext()),ParcelFileDescriptor.MODE_READ_ONLY);
    }
    @Override public Cursor query(Uri uri,String[] fields,String filter,String[] args,String order){
        if(!URI.equals(uri))return null;
        if(fields==null)fields=new String[]{OpenableColumns.DISPLAY_NAME,OpenableColumns.SIZE};
        MatrixCursor c=new MatrixCursor(fields);MatrixCursor.RowBuilder row=c.newRow();
        for(String field:fields){
            if(OpenableColumns.SIZE.equals(field))row.add(file(getContext()).length());
            else row.add(OpenableColumns.DISPLAY_NAME.equals(field)?"NEXUS.apk":null);
        }
        return c;
    }
    public Uri insert(Uri u,ContentValues v){throw new UnsupportedOperationException();}
    public int delete(Uri u,String s,String[] a){throw new UnsupportedOperationException();}
    public int update(Uri u,ContentValues v,String s,String[] a){throw new UnsupportedOperationException();}
}
