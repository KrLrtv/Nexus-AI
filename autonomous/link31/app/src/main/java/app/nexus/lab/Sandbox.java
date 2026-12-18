package app.nexus.lab;
import android.app.Service;
import android.content.Intent;
import android.os.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicBoolean;
public final class Sandbox extends Service {
    static final String NAME="app.nexus.lab.numeric";
    private static final int VERSION=2;
    private static final AtomicBoolean busy=new AtomicBoolean();
    private static final ScheduledThreadPoolExecutor guard=new ScheduledThreadPoolExecutor(1);
    private static final ThreadPoolExecutor requests=new ThreadPoolExecutor(1,1,15,TimeUnit.SECONDS,new ArrayBlockingQueue<Runnable>(1));
    static {guard.setRemoveOnCancelPolicy(true);requests.allowCoreThreadTimeOut(true);}
    public IBinder onBind(Intent intent){
        final int owner=intent.getIntExtra("owner",-1);
        if(owner<0||owner==android.os.Process.myUid())return null;
        return new Binder(){
            @Override protected boolean onTransact(int code,Parcel data,Parcel reply,int flags)throws RemoteException{
                if(code!=FIRST_CALL_TRANSACTION)return super.onTransact(code,data,reply,flags);
                data.enforceInterface(NAME);
                if(Binder.getCallingUid()!=owner||data.hasFileDescriptors()||
                   data.dataAvail()>8192||data.readInt()!=VERSION)throw new SecurityException("Session");
                long expiry=data.readLong(),now=SystemClock.elapsedRealtime();
                if(expiry<=now||expiry>now+2000)throw new IllegalArgumentException("Deadline");
                String source=data.readString();int count=data.readInt();
                if(source==null||source.length()>NumericProgram.MAX||count<3||count>384||count%3!=0||data.dataAvail()!=count*8)
                    throw new IllegalArgumentException("Packet");
                double[] xyz=new double[count];for(int i=0;i<count;i++)xyz[i]=Formula.finite(data.readDouble());
                if(!busy.compareAndSet(false,true))throw new IllegalStateException("Busy");
                AtomicBoolean running=new AtomicBoolean(true);
                ScheduledFuture<?> timer=guard.schedule(()->{
                    if(running.compareAndSet(true,false)&&android.os.Process.myUid()!=owner)
                        android.os.Process.killProcess(android.os.Process.myPid());
                },expiry-now,TimeUnit.MILLISECONDS);
                try{
                    double[] out=Formula.run(source,xyz);
                    if(SystemClock.elapsedRealtime()>=expiry)throw new IllegalArgumentException("Deadline");
                    reply.writeNoException();reply.writeDoubleArray(out);return true;
                }finally{running.set(false);timer.cancel(false);busy.set(false);}
            }
        };
    }
    static double[] evaluate(IBinder binder,String source,double[] xyz)throws Exception {
        if(source==null||source.length()>NumericProgram.MAX||xyz==null||xyz.length<3||xyz.length>384||xyz.length%3!=0)
            throw new IllegalArgumentException("Packet");
        long expiry=SystemClock.elapsedRealtime()+2000;
        Future<double[]> result=requests.submit(()->exchange(binder,source,xyz,expiry));
        try{return result.get(2150,TimeUnit.MILLISECONDS);}
        catch(ExecutionException e){if(e.getCause() instanceof Exception)throw (Exception)e.getCause();throw new RemoteException();}
        finally{result.cancel(true);}
    }
    private static double[] exchange(IBinder binder,String source,double[] xyz,long expiry)throws Exception{
        Parcel in=Parcel.obtain(),out=Parcel.obtain();
        try{
            in.writeInterfaceToken(NAME);in.writeInt(VERSION);in.writeLong(expiry);
            in.writeString(source);in.writeInt(xyz.length);for(double v:xyz)in.writeDouble(Formula.finite(v));
            if(!binder.transact(IBinder.FIRST_CALL_TRANSACTION,in,out,0))throw new RemoteException();
            out.readException();
            if(out.dataAvail()!=4+xyz.length/3*8||out.hasFileDescriptors()||SystemClock.elapsedRealtime()>=expiry)throw new RemoteException();
            double[] result=out.createDoubleArray();
            if(result==null||result.length*3!=xyz.length)throw new RemoteException();
            for(double d:result)Formula.finite(d);
            return result;
        }finally{in.recycle();out.recycle();}
    }
}
