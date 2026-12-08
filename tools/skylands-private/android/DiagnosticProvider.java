package dev.skylands.nativeapp;
import android.content.*;
import android.database.Cursor;
import android.database.MatrixCursor;
import android.net.Uri;
import android.os.ParcelFileDescriptor;
import android.provider.OpenableColumns;
import java.io.*;

public final class DiagnosticProvider extends ContentProvider {
    public boolean onCreate(){return true;}
    private File resolve(Uri uri)throws FileNotFoundException{
        if(uri==null||!uri.getAuthority().equals(getContext().getPackageName()+".diagnostics")||uri.getPathSegments().size()!=1)
            throw new FileNotFoundException("URI inválida");
        String name=uri.getLastPathSegment();if(!DiagnosticBundle.allowed(name))throw new FileNotFoundException("Nome inválido");
        try{
            File dir=DiagnosticBundle.directory(getContext()).getCanonicalFile();
            File f=new File(dir,name).getCanonicalFile();
            if(!f.getParentFile().equals(dir)||!f.isFile())throw new FileNotFoundException("Relatório indisponível");
            return f;
        }catch(IOException e){throw new FileNotFoundException("Relatório indisponível");}
    }
    public String getType(Uri uri){return "application/zip";}
    public ParcelFileDescriptor openFile(Uri uri,String mode)throws FileNotFoundException{
        if(!"r".equals(mode))throw new FileNotFoundException("Somente leitura");
        return ParcelFileDescriptor.open(resolve(uri),ParcelFileDescriptor.MODE_READ_ONLY);
    }
    public Cursor query(Uri uri,String[] projection,String selection,String[] args,String sort){
        try{
            File f=resolve(uri);String[] cols=projection==null?new String[]{OpenableColumns.DISPLAY_NAME,OpenableColumns.SIZE}:projection;
            MatrixCursor c=new MatrixCursor(cols);Object[] row=new Object[cols.length];
            for(int i=0;i<cols.length;i++)row[i]=OpenableColumns.DISPLAY_NAME.equals(cols[i])?f.getName():OpenableColumns.SIZE.equals(cols[i])?Long.valueOf(f.length()):null;
            c.addRow(row);return c;
        }catch(FileNotFoundException e){return null;}
    }
    public Uri insert(Uri uri,ContentValues values){throw new UnsupportedOperationException();}
    public int delete(Uri uri,String s,String[] a){throw new UnsupportedOperationException();}
    public int update(Uri uri,ContentValues v,String s,String[] a){throw new UnsupportedOperationException();}
}
