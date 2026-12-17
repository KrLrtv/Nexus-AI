package app.nexus.lab;
import android.app.Service;
import android.content.Intent;
import android.os.*;
public final class Sandbox extends Service {
    static final String NAME="app.nexus.lab.numeric";
    public IBinder onBind(Intent intent){
        return new Binder(){
            @Override protected boolean onTransact(int code,Parcel data,Parcel reply,int flags)throws RemoteException{
                if(code!=FIRST_CALL_TRANSACTION)return super.onTransact(code,data,reply,flags);
                data.enforceInterface(NAME);
                if(data.dataAvail()>8192)throw new IllegalArgumentException("Packet");
                double[] out=Formula.run(data.readString(),data.createDoubleArray());
                reply.writeNoException();reply.writeDoubleArray(out);return true;
            }
        };
    }
    static double[] evaluate(IBinder binder,String source,double[] xyz)throws Exception {
        Parcel in=Parcel.obtain(),out=Parcel.obtain();
        try{
            in.writeInterfaceToken(NAME);in.writeString(source);in.writeDoubleArray(xyz);
            if(!binder.transact(IBinder.FIRST_CALL_TRANSACTION,in,out,0))throw new RemoteException();
            out.readException();double[] result=out.createDoubleArray();
            if(result==null||result.length*3!=xyz.length)throw new RemoteException();
            for(double d:result)Formula.finite(d);
            return result;
        }finally{in.recycle();out.recycle();}
    }
}
