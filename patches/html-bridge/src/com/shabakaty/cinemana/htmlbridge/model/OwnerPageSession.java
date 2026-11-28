package com.shabakaty.cinemana.htmlbridge.model;
import java.util.*;

/** Native-owned item/group cursors sharing one active ticket across all kinds
 * and renderer generations. Detach never releases an in-flight owner read.
 * The existing standalone lab may omit the group source; groups then fail closed.
 */
public final class OwnerPageSession {
    public enum Move { FIRST, NEXT, REFRESH }
    public static final class View {
        public final long generation, serial;
        public final OwnerPageRead.Status status;
        public final boolean hasMore, groups;
        public final List<OwnerPageRead.Row> rows;
        public final List<OwnerGroupRead.Row> groupRows;
        private View(long g,long s,OwnerPageRead.Page p){
            generation=g;serial=s;status=p.status;hasMore=p.hasMore;groups=false;
            rows=p.rows;groupRows=Collections.emptyList();
        }
        private View(long g,long s,OwnerGroupRead.Page p){
            generation=g;serial=s;status=OwnerPageRead.Status.valueOf(p.status.name());
            hasMore=p.hasMore;groups=true;rows=Collections.emptyList();groupRows=p.rows;
        }
    }
    public static final class CreateView {
        public final long generation,serial;
        public final OwnerGroupCreate.Status status;
        private CreateView(long generation,long serial,OwnerGroupCreate.Status status){
            this.generation=generation;this.serial=serial;this.status=status;
        }
    }
    public static final class Ticket {
        private final OwnerPageSession owner;
        private final long generation,serial;
        private final String cursor;
        private final Integer groupCursor;
        private final boolean groups;
        private final String createName;
        private boolean started;
        private Ticket(OwnerPageSession o,long g,long s,String c,Integer gc,boolean groups){
            this(o,g,s,c,gc,groups,null);
        }
        private Ticket(OwnerPageSession o,long g,long s,String c,Integer gc,boolean groups,String name){
            owner=o;generation=g;serial=s;cursor=c;groupCursor=gc;this.groups=groups;createName=name;
        }
    }
    private final OwnerPageRead read;
    private final OwnerGroupRead groupRead;
    private final OwnerGroupCreate groupCreate;
    private long generation,lastSerial;
    private boolean attached,loaded,hasMore,groupLoaded,groupMore;
    // An ambiguous transaction release may leave this worker inside an outer
    // transaction. Never render uncommitted rows or admit another write from it.
    // Only a fresh owner process can recover this fail-closed condition.
    private boolean writeUncertain;
    private String current,next;
    private Integer groupCurrent,groupNext;
    private Ticket active;
    public OwnerPageSession(OwnerPageRead read){this(read,null);}
    public OwnerPageSession(OwnerPageRead read,OwnerGroupRead groupRead){
        this(read,groupRead,null);
    }
    public OwnerPageSession(OwnerPageRead read,OwnerGroupRead groupRead,OwnerGroupCreate groupCreate){
        this.read=Objects.requireNonNull(read);this.groupRead=groupRead;this.groupCreate=groupCreate;
    }
    public synchronized boolean attach(long g){
        if(g<=generation||g<=0)return false;
        generation=g;attached=true;lastSerial=0;reset();return true;
    }
    public synchronized void detach(long g){
        if(g==generation){attached=false;reset();}
    }
    private void reset(){
        loaded=false;hasMore=false;current=null;next=null;
        groupLoaded=false;groupMore=false;groupCurrent=null;groupNext=null;
    }
    public synchronized Ticket begin(long g,long serial,Move move){return begin(g,serial,move,false);}
    public synchronized Ticket beginGroups(long g,long serial,Move move){return begin(g,serial,move,true);}
    private Ticket begin(long g,long serial,Move move,boolean groups){
        if(writeUncertain||!attached||g!=generation||serial<=lastSerial||serial<=0||active!=null||move==null)return null;
        if(groups&&groupRead==null)return null;
        boolean ready=groups?groupLoaded:loaded,more=groups?groupMore:hasMore;
        if(move==Move.NEXT&&(!ready||!more))return null;
        if(move==Move.REFRESH&&!ready)return null;
        String cursor=groups||move==Move.FIRST?null:move==Move.NEXT?next:current;
        Integer groupCursor=!groups||move==Move.FIRST?null:move==Move.NEXT?groupNext:groupCurrent;
        lastSerial=serial;
        active=new Ticket(this,g,serial,cursor,groupCursor,groups);return active;
    }
    // One create reserves the same slot and serial sequence as both readers.
    public synchronized Ticket beginCreate(long g,long serial,String name){
        if(writeUncertain||groupCreate==null||!groupLoaded||!attached||g!=generation||serial<=lastSerial||
            serial<=0||active!=null||!OwnerGroupCreate.validName(name))return null;
        lastSerial=serial;
        active=new Ticket(this,g,serial,null,null,true,name);return active;
    }
    public CreateView executeCreate(Ticket t){
        synchronized(this){
            if(t==null||t.owner!=this||t!=active||t.started||t.createName==null)return null;
            if(!attached||t.generation!=generation){active=null;return null;}
            t.started=true;
        }
        try{
            OwnerGroupCreate.Status status=groupCreate.create(t.createName);
            synchronized(this){
                if(status==OwnerGroupCreate.Status.UNKNOWN)writeUncertain=true;
                if(!attached||t.generation!=generation)return null;
                // Any attempted create may have changed the group set. Force a
                // fresh FIRST; never reuse cursors or auto-retry an unknown write.
                groupLoaded=false;groupMore=false;groupCurrent=null;groupNext=null;
                return new CreateView(t.generation,t.serial,status);
            }
        }finally{synchronized(this){if(active==t)active=null;}}
    }
    public synchronized boolean isCurrentCreate(CreateView v){
        return v!=null&&attached&&generation==v.generation&&lastSerial==v.serial;
    }
    // Only abandon a ticket that never reached the worker.
    public synchronized boolean abandon(Ticket t){
        if(t==null||t!=active||t.started)return false;
        active=null;return true;
    }
    public View execute(Ticket t)throws Exception{
        synchronized(this){
            if(t==null||t.owner!=this||t!=active||t.started||t.createName!=null)return null;
            if(!attached||t.generation!=generation){active=null;return null;}
            t.started=true;
        }
        try{
            if(t.groups){
                OwnerGroupRead.Page result=groupRead.read(t.groupCursor);
                synchronized(this){
                    if(!attached||t.generation!=generation)return null;
                    if(result.status==OwnerGroupRead.Status.OBSERVED){
                        groupCurrent=t.groupCursor;groupNext=result.nextNativeCursor;groupMore=result.hasMore;groupLoaded=true;
                    }
                    return new View(t.generation,t.serial,result);
                }
            }
            OwnerPageRead.Page result=read.read(t.cursor);
            synchronized(this){
                if(!attached||t.generation!=generation)return null;
                if(result.status==OwnerPageRead.Status.OBSERVED){
                    current=t.cursor;next=result.nextNativeCursor;hasMore=result.hasMore;loaded=true;
                }
                return new View(t.generation,t.serial,result);
            }
        }finally{
            synchronized(this){if(active==t)active=null;}
        }
    }
    public synchronized boolean isCurrent(View v){
        return v!=null&&attached&&generation==v.generation&&lastSerial==v.serial;
    }
}
