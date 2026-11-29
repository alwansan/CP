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
        public final boolean hasMore, groups, members;
        public final List<OwnerPageRead.Row> rows;
        public final List<OwnerGroupRead.Row> groupRows;
        // Dormant native core envelopes only; existing IPC never serializes these.
        public final List<String> itemHandles;
        public final boolean destinations;
        public final String rootHandle;
        private View(long g,long s,OwnerPageRead.Page p){this(g,s,p,false);}
        private View(long g,long s,OwnerPageRead.Page p,boolean members){this(g,s,p,members,Collections.emptyList());}
        private View(long g,long s,OwnerPageRead.Page p,boolean members,List<String> itemHandles){
            generation=g;serial=s;status=p.status;hasMore=p.hasMore;groups=false;this.members=members;
            rows=p.rows;groupRows=Collections.emptyList();this.itemHandles=itemHandles;destinations=false;rootHandle=null;
        }
        private View(long g,long s,OwnerGroupRead.Page p){this(g,s,p,false,null);}
        private View(long g,long s,OwnerGroupRead.Page p,boolean destinations,String rootHandle){
            generation=g;serial=s;status=OwnerPageRead.Status.valueOf(p.status.name());
            hasMore=p.hasMore;groups=true;members=false;rows=Collections.emptyList();groupRows=p.rows;
            this.destinations=destinations;this.rootHandle=rootHandle;itemHandles=Collections.emptyList();
        }
    }
    public static final class CreateView {
        public final long generation,serial;
        public final OwnerGroupCreate.Status status;
        private CreateView(long generation,long serial,OwnerGroupCreate.Status status){
            this.generation=generation;this.serial=serial;this.status=status;
        }
    }
    public static final class MutationView {
        public final long generation,serial;
        public final OwnerGroupMutation.Status status;
        public final OwnerGroupMutation.Action action;
        public final String token,title,newName;
        public final int memberCount;
        private MutationView(long g,long s,OwnerGroupMutation.Status status,OwnerGroupMutation.Prepared p){
            generation=g;serial=s;this.status=status;
            action=p==null?null:p.action;token=p==null?null:p.token;
            title=p==null?null:p.snapshot.group.name;newName=p==null?null:p.newName;
            memberCount=p==null?0:p.snapshot.members.size();
        }
    }
    public static final class ItemMutationView {
        public final long generation,serial;
        public final OwnerGroupMutation.Status status;
        public final String token,title,sourceTitle,destinationTitle;
        public final boolean sourceRoot,destinationRoot;
        private ItemMutationView(long g,long s,OwnerGroupMutation.Status status,OwnerItemMembership.Prepared p){
            generation=g;serial=s;this.status=status;
            token=p==null?null:p.token;title=p==null?null:p.before.item.title;
            sourceRoot=p!=null&&p.from==0;destinationRoot=p!=null&&p.to==0;
            sourceTitle=p==null||p.before.from==null?null:p.before.from.group.name;
            destinationTitle=p==null||p.before.to==null?null:p.before.to.group.name;
        }
    }
    private static final class ItemRoute {
        final BoundedDownloadRead.AppRow item;
        final OwnerGroupRead.NativeRow member;
        ItemRoute(BoundedDownloadRead.AppRow item,OwnerGroupRead.NativeRow member){this.item=item;this.member=member;}
    }
    public static final class Ticket {
        private final OwnerPageSession owner;
        private final long generation,serial;
        private final String cursor;
        private final Integer groupCursor;
        private final boolean groups;
        private final String createName;
        private final OwnerGroupRead.NativeRow member;
        private boolean started;
        private OwnerGroupRead.NativeRow mutationTarget;
        private OwnerGroupMutation.Action mutationAction;
        private String mutationName;
        private OwnerGroupMutation.Prepared confirmation;
        private ItemRoute destinations;
        private OwnerItemMembership.Selection itemSelection;
        private OwnerItemMembership.Prepared itemConfirmation;
        private boolean itemMutation(){return itemSelection!=null||itemConfirmation!=null;}
        private boolean mutation(){return mutationTarget!=null||confirmation!=null;}
        private Ticket(OwnerPageSession o,long g,long s,String c,Integer gc,boolean groups){
            this(o,g,s,c,gc,groups,null);
        }
        private Ticket(OwnerPageSession o,long g,long s,String c,Integer gc,boolean groups,String name){
            this(o,g,s,c,gc,groups,name,null);
        }
        private Ticket(OwnerPageSession o,long g,long s,String c,Integer gc,boolean groups,String name,OwnerGroupRead.NativeRow member){
            owner=o;generation=g;serial=s;cursor=c;groupCursor=gc;this.groups=groups;createName=name;this.member=member;
        }
    }
    private final OwnerPageRead read;
    private final OwnerGroupRead groupRead;
    private final OwnerGroupCreate groupCreate;
    private final OwnerGroupMutation groupMutation;
    private OwnerGroupMutation.Prepared pendingMutation;
    private final OwnerItemMembership itemMutation;
    private OwnerItemMembership.Prepared pendingItem;
    private Map<String,ItemRoute> itemSelections=Collections.emptyMap();
    private ItemRoute itemRoute;
    private Map<String,OwnerGroupRead.NativeRow> destinationSelections=Collections.emptyMap();
    private String rootHandle;
    private Integer destinationCurrent,destinationNext;
    private boolean destinationLoaded,destinationMore;
    private long generation,lastSerial;
    private boolean attached,loaded,hasMore,groupLoaded,groupMore;
    // An ambiguous transaction release may leave this worker inside an outer
    // transaction. Never render uncommitted rows or admit another write from it.
    // Only a fresh owner process can recover this fail-closed condition.
    private boolean writeUncertain;
    private String current,next;
    private Integer groupCurrent,groupNext;
    // Only the latest observed group page in this generation owns selection
    // capabilities. No caller-supplied native group or cursor is accepted.
    private Map<String,OwnerGroupRead.NativeRow> selections=Collections.emptyMap();
    private OwnerGroupRead.NativeRow member;
    private String memberCurrent,memberNext;
    private boolean memberLoaded,memberMore;
    private Ticket active;
    public OwnerPageSession(OwnerPageRead read){this(read,null);}
    public OwnerPageSession(OwnerPageRead read,OwnerGroupRead groupRead){
        this(read,groupRead,null);
    }
    public OwnerPageSession(OwnerPageRead read,OwnerGroupRead groupRead,OwnerGroupCreate groupCreate){
        this(read,groupRead,groupCreate,null);
    }
    public OwnerPageSession(OwnerPageRead read,OwnerGroupRead groupRead,OwnerGroupCreate groupCreate,OwnerGroupMutation groupMutation){
        this(read,groupRead,groupCreate,groupMutation,null);
    }
    OwnerPageSession(OwnerPageRead read,OwnerGroupRead groupRead,OwnerGroupCreate groupCreate,OwnerGroupMutation groupMutation,OwnerItemMembership itemMutation){
        this.read=Objects.requireNonNull(read);this.groupRead=groupRead;this.groupCreate=groupCreate;this.groupMutation=groupMutation;
        this.itemMutation=itemMutation;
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
        clearMember();
    }
    private void clearItem(){
        if(pendingItem!=null){itemMutation.cancel(pendingItem);pendingItem=null;}
        itemSelections=Collections.emptyMap();itemRoute=null;destinationSelections=Collections.emptyMap();
        rootHandle=null;destinationCurrent=null;destinationNext=null;destinationLoaded=false;destinationMore=false;
    }
    private void clearMember(){
        clearItem();selections=Collections.emptyMap();member=null;pendingMutation=null;
        memberCurrent=null;memberNext=null;memberLoaded=false;memberMore=false;
    }
    public synchronized boolean leaveMembers(long g){
        if(!attached||g!=generation||member==null)return false;
        // Invalidate the route, but do not release a queued/running owner ticket.
        clearMember();return true;
    }
    // The IPC Back consumes a fresh serial even while a member ticket is
    // running. Retire the selection, never release that worker early.
    public synchronized boolean leaveMembers(long g,long serial){
        if(serial<=0||serial<=lastSerial||!leaveMembers(g))return false;
        lastSerial=serial;return true;
    }
    public synchronized Ticket beginMembers(long g,long serial,String handle){
        if(writeUncertain||!attached||g!=generation||serial<=lastSerial||serial<=0||active!=null||member!=null||
            handle==null||!handle.matches("m:[0-9a-f]{64}"))return null;
        OwnerGroupRead.NativeRow selected=selections.get(handle);
        if(selected==null||!selected.selectable)return null;
        clearMember();member=selected;lastSerial=serial;
        active=new Ticket(this,g,serial,null,null,false,null,selected);return active;
    }
    public synchronized Ticket beginMemberPage(long g,long serial,Move move){
        if(writeUncertain||!attached||g!=generation||serial<=lastSerial||serial<=0||active!=null||member==null||
            !memberLoaded||move==null||move==Move.FIRST||(move==Move.NEXT&&!memberMore))return null;
        clearItem();lastSerial=serial;
        active=new Ticket(this,g,serial,move==Move.NEXT?memberNext:memberCurrent,null,false,null,member);return active;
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
        clearMember();lastSerial=serial;
        active=new Ticket(this,g,serial,cursor,groupCursor,groups);return active;
    }
    // One create reserves the same slot and serial sequence as both readers.
    public synchronized Ticket beginCreate(long g,long serial,String name){
        if(writeUncertain||groupCreate==null||!groupLoaded||member!=null||!attached||g!=generation||serial<=lastSerial||
            serial<=0||active!=null||!OwnerGroupCreate.validName(name))return null;
        clearMember();lastSerial=serial;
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
    // Prepare is a read-only native observation tied to the latest group page.
    // The selection is consumed even if the worker rejects the operation.
    public synchronized Ticket beginMutation(long g,long serial,String handle,OwnerGroupMutation.Action action,String name){
        if(writeUncertain||groupMutation==null||!groupLoaded||member!=null||!attached||g!=generation||
            serial<=lastSerial||serial<=0||active!=null||!OwnerGroupMutation.valid(action,name)||
            handle==null||!handle.matches("m:[0-9a-f]{64}"))return null;
        OwnerGroupRead.NativeRow target=selections.get(handle);
        if(target==null||!target.selectable)return null;
        clearMember();lastSerial=serial;
        active=new Ticket(this,g,serial,null,null,true);
        active.mutationTarget=target;active.mutationAction=action;active.mutationName=name;
        return active;
    }
    public synchronized Ticket beginConfirmMutation(long g,long serial,String token){
        if(writeUncertain||groupMutation==null||!attached||g!=generation||serial<=lastSerial||serial<=0||
            active!=null||pendingMutation==null||!OwnerGroupMutation.tokenShape(token)||!pendingMutation.token.equals(token))return null;
        OwnerGroupMutation.Prepared p=pendingMutation;
        clearMember();lastSerial=serial;
        groupLoaded=false;groupMore=false;groupCurrent=null;groupNext=null;
        active=new Ticket(this,g,serial,null,null,true);active.confirmation=p;
        return active;
    }
    public synchronized boolean cancelMutation(long g,long serial,String token){
        if(writeUncertain||!attached||g!=generation||serial<=lastSerial||serial<=0||active!=null||
            pendingMutation==null||!OwnerGroupMutation.tokenShape(token)||!pendingMutation.token.equals(token))return false;
        clearMember();lastSerial=serial;return true;
    }
    public MutationView executeMutation(Ticket t){
        synchronized(this){
            if(t==null||t.owner!=this||t!=active||t.started||!t.mutation())return null;
            if(!attached||t.generation!=generation){active=null;return null;}
            t.started=true;
        }
        try{
            OwnerGroupMutation.Preparation observation=t.confirmation==null?
                groupMutation.prepare(t.mutationTarget,t.mutationAction,t.mutationName):null;
            OwnerGroupMutation.Status status=observation==null?groupMutation.commit(t.confirmation):observation.status;
            synchronized(this){
                if(status==OwnerGroupMutation.Status.UNKNOWN)writeUncertain=true;
                if(!attached||t.generation!=generation)return null;
                if(observation!=null)pendingMutation=observation.prepared;
                return new MutationView(t.generation,t.serial,status,pendingMutation);
            }
        }catch(RuntimeException|Error e){
            synchronized(this){writeUncertain=true;}
            throw e;
        }finally{synchronized(this){if(active==t)active=null;}}
    }
    public synchronized boolean isCurrentMutation(MutationView v){
        return v!=null&&attached&&generation==v.generation&&lastSerial==v.serial&&
            (v.status!=OwnerGroupMutation.Status.PREPARED||(pendingMutation!=null&&pendingMutation.token.equals(v.token)));
    }
    // Separate per-page item capability, issued only for an observed completed
    // transfer with exact native metadata. None of this is exposed via IPC yet.
    private List<String> observeItems(OwnerPageRead.Page p,OwnerGroupRead.NativeRow member){
        itemSelections=Collections.emptyMap();
        if(itemMutation==null||p.status!=OwnerPageRead.Status.OBSERVED)return Collections.emptyList();
        List<String> handles=new ArrayList<>();Map<String,ItemRoute> map=new HashMap<>();
        for(int i=0;i<p.rows.size();i++){
            OwnerPageRead.Row row=p.rows.get(i);BoundedDownloadRead.AppRow a=p.nativeRows.get(i);
            String handle="";
            if(row.result==BoundedDownloadRead.Result.OBSERVED&&row.transport==DownloadModel.Transport.COMPLETED&&
                OwnerItemMembership.exactItem(a)){
                handle="u:"+UUID.randomUUID().toString();
                if(map.put(handle,new ItemRoute(a,member))!=null)throw new IllegalStateException("item capability collision");
            }
            handles.add(handle);
        }
        itemSelections=Collections.unmodifiableMap(map);return Collections.unmodifiableList(handles);
    }
    private boolean itemAdmission(long g,long serial){
        return !writeUncertain&&itemMutation!=null&&groupRead!=null&&attached&&g==generation&&serial>0&&serial>lastSerial&&active==null;
    }
    public synchronized Ticket beginItemDestinations(long g,long serial,String handle){
        if(!itemAdmission(g,serial)||handle==null||!handle.matches("u:[0-9a-f-]{36}"))return null;
        ItemRoute selected=itemSelections.get(handle);
        if(selected==null)return null;
        reset();itemRoute=selected;lastSerial=serial;
        active=new Ticket(this,g,serial,null,null,true);active.destinations=selected;return active;
    }
    public synchronized Ticket beginItemDestinationPage(long g,long serial,Move move){
        if(!itemAdmission(g,serial)||itemRoute==null||!destinationLoaded||move==null||move==Move.FIRST||
            (move==Move.NEXT&&!destinationMore))return null;
        destinationSelections=Collections.emptyMap();rootHandle=null;lastSerial=serial;
        active=new Ticket(this,g,serial,null,move==Move.NEXT?destinationNext:destinationCurrent,true);
        active.destinations=itemRoute;return active;
    }
    public synchronized boolean leaveItemDestinations(long g,long serial){
        if(!attached||g!=generation||serial<=0||serial<=lastSerial||itemRoute==null)return false;
        // Even during an in-flight destination read, retire route but keep active ticket.
        reset();lastSerial=serial;return true;
    }
    public synchronized Ticket beginItemMutation(long g,long serial,String destination){
        if(!itemAdmission(g,serial)||itemRoute==null||!destinationLoaded||destination==null)return null;
        OwnerGroupRead.NativeRow to=destinationSelections.get(destination);
        if(to==null&&(rootHandle==null||!rootHandle.equals(destination)))return null;
        OwnerItemMembership.Selection selection=OwnerItemMembership.Selection.observed(itemRoute.item,itemRoute.member,to);
        if(!selection.valid())return null;
        reset();lastSerial=serial;
        active=new Ticket(this,g,serial,null,null,false);active.itemSelection=selection;return active;
    }
    public synchronized Ticket beginConfirmItem(long g,long serial,String token){
        if(!itemAdmission(g,serial)||pendingItem==null||token==null||!pendingItem.token.equals(token))return null;
        OwnerItemMembership.Prepared p=pendingItem;pendingItem=null;
        reset();lastSerial=serial;active=new Ticket(this,g,serial,null,null,false);active.itemConfirmation=p;return active;
    }
    public synchronized boolean cancelItem(long g,long serial,String token){
        if(!itemAdmission(g,serial)||pendingItem==null||token==null||!pendingItem.token.equals(token))return false;
        reset();lastSerial=serial;return true;
    }
    public ItemMutationView executeItemMutation(Ticket t){
        synchronized(this){
            if(t==null||t.owner!=this||t!=active||t.started||!t.itemMutation())return null;
            if(!attached||t.generation!=generation){
                if(t.itemConfirmation!=null)itemMutation.cancel(t.itemConfirmation);
                active=null;return null;
            }
            t.started=true;
        }
        try{
            OwnerItemMembership.Preparation observation=t.itemConfirmation==null?itemMutation.prepare(t.itemSelection):null;
            OwnerGroupMutation.Status status=observation==null?itemMutation.commit(t.itemConfirmation):observation.status;
            synchronized(this){
                if(status==OwnerGroupMutation.Status.UNKNOWN)writeUncertain=true;
                if(!attached||t.generation!=generation){
                    if(observation!=null&&observation.prepared!=null)itemMutation.cancel(observation.prepared);
                    return null;
                }
                if(observation!=null)pendingItem=observation.prepared;
                return new ItemMutationView(t.generation,t.serial,status,pendingItem);
            }
        }catch(RuntimeException|Error e){
            synchronized(this){writeUncertain=true;}
            throw e;
        }finally{synchronized(this){if(active==t)active=null;}}
    }
    public synchronized boolean isCurrentItem(ItemMutationView v){
        return v!=null&&attached&&generation==v.generation&&lastSerial==v.serial&&
            (v.status!=OwnerGroupMutation.Status.PREPARED||(pendingItem!=null&&pendingItem.token.equals(v.token)));
    }
    // Only abandon a ticket that never reached the worker.
    public synchronized boolean abandon(Ticket t){
        if(t==null||t!=active||t.started)return false;
        if(t.member!=null||t.destinations!=null)clearMember();
        if(t.itemConfirmation!=null)itemMutation.cancel(t.itemConfirmation);
        active=null;return true;
    }
    public View execute(Ticket t)throws Exception{
        synchronized(this){
            if(t==null||t.owner!=this||t!=active||t.started||t.createName!=null||t.mutation()||t.itemMutation())return null;
            if(!attached||t.generation!=generation||(t.member!=null&&member!=t.member)||(t.destinations!=null&&itemRoute!=t.destinations)){active=null;return null;}
            t.started=true;
        }
        try{
            if(t.destinations!=null){
                OwnerGroupRead.Page result=groupRead.read(t.groupCursor);
                synchronized(this){
                    if(!attached||t.generation!=generation||itemRoute!=t.destinations)return null;
                    destinationLoaded=result.status==OwnerGroupRead.Status.OBSERVED;
                    destinationMore=destinationLoaded&&result.hasMore;
                    destinationCurrent=destinationLoaded?t.groupCursor:null;
                    destinationNext=destinationLoaded?result.nextNativeCursor:null;
                    destinationSelections=destinationLoaded?result.selections:Collections.emptyMap();
                    rootHandle=destinationLoaded&&itemRoute.item.collection!=0?"r:"+UUID.randomUUID().toString():null;
                    return new View(t.generation,t.serial,result,true,rootHandle);
                }
            }
            if(t.member!=null){
                OwnerPageRead.Page result=read.readMembers(t.member,t.cursor);
                synchronized(this){
                    if(!attached||t.generation!=generation||member!=t.member)return null;
                    memberLoaded=result.status==OwnerPageRead.Status.OBSERVED;
                    memberMore=memberLoaded&&result.hasMore;
                    memberCurrent=memberLoaded?t.cursor:null;
                    memberNext=memberLoaded?result.nextNativeCursor:null;
                    return new View(t.generation,t.serial,result,true,observeItems(result,member));
                }
            }
            if(t.groups){
                OwnerGroupRead.Page result=groupRead.read(t.groupCursor);
                synchronized(this){
                    if(!attached||t.generation!=generation)return null;
                    if(result.status==OwnerGroupRead.Status.OBSERVED){
                        groupCurrent=t.groupCursor;groupNext=result.nextNativeCursor;groupMore=result.hasMore;groupLoaded=true;
                        selections=result.selections;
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
                return new View(t.generation,t.serial,result,false,observeItems(result,null));
            }
        }finally{
            synchronized(this){if(active==t)active=null;}
        }
    }
    public synchronized boolean isCurrent(View v){
        return v!=null&&attached&&generation==v.generation&&lastSerial==v.serial&&(!v.members||member!=null)&&(!v.destinations||itemRoute!=null);
    }
}
