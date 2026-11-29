import java.util.*;
public final class PreviewWitnessTest {
    static int n;
    static void check(boolean ok,String why){if(!ok)throw new AssertionError(why);n++;}
    static boolean obs(PreviewWitness x,long view,long rev,boolean settled,boolean adapter,boolean all,String[] ids,String[] labels,boolean[] selected){return x.observe(view,rev,settled,adapter,all,ids,labels,selected);}
    public static void main(String[] args)throws Exception{
        List<String> out=new ArrayList<>();
        PreviewWitness a=new PreviewWitness(1,out::add);
        String[] ids={"PRIVATE-ROW-A","19"}, labels={"third","first"};
        boolean[] selected={false,true};
        check(!obs(a,1,0,true,true,false,ids,labels,selected),"no invalidation");
        check(a.invalidate(1,1),"initial invalidation");
        check(!obs(a,1,1,false,true,true,ids,labels,selected),"pre-bind");
        check(!obs(a,1,1,true,false,true,ids,labels,selected),"wrong adapter");
        check(out.isEmpty(),"no speculative delivery");
        check(obs(a,1,1,true,true,true,ids,labels,selected),"post-transform");
        String first="OBSERVED_UNVERIFIED|1|1|1|2|0:5:third|1:5:first";
        check(out.equals(List.of(first)),"preserve order/selection and separate Show All");
        labels[0]="mutated";selected[0]=true;
        check(out.get(0).equals(first) && !out.get(0).contains("PRIVATE-ROW-A"),"immutable scalar/no IDs");
        check(!obs(a,1,1,true,true,false,ids,labels,selected),"duplicate delivery");
        check(a.invalidate(1,2),"next binding");
        check(!obs(a,1,1,true,true,false,ids,labels,selected),"stale revision");
        check(!obs(a,2,2,true,true,false,ids,labels,selected),"wrong child view");
        check(!obs(a,1,2,true,true,false,new String[]{"01","1"},labels,selected),"numeric alias");
        check(!obs(a,1,2,true,true,false,new String[]{"1","non-numeric"},labels,selected),"position fallback collision");
        check(!obs(a,1,2,true,true,false,new String[]{"same","same"},labels,selected),"exact duplicate");
        check(!obs(a,1,2,true,true,false,new String[]{null,"2"},labels,selected),"null ID");
        check(!obs(a,1,2,true,true,false,new String[]{"1","2","3","4","5","6"},new String[6],new boolean[6]),"bound");
        check(out.size()==1,"no partial delivery");
        check(obs(a,1,2,true,true,false,new String[0],new String[0],new boolean[0]),"observed zero rows");
        check(out.get(1).equals("OBSERVED_UNVERIFIED|1|2|0|0"),"zero is not fresh empty");
        check(a.invalidate(1,3),"pending at destruction");
        a.close();a.close();
        check(!obs(a,1,3,true,true,false,ids,labels,selected) && !a.invalidate(1,4),"late after close");
        PreviewWitness b=new PreviewWitness(2,out::add);
        check(b.invalidate(2,1),"new child");
        check(!obs(b,1,1,true,true,false,ids,labels,selected),"old generation");
        boolean[] other={true};
        Thread worker=new Thread(()->other[0]=obs(b,2,1,true,true,false,ids,labels,selected));
        worker.start();worker.join();
        check(!other[0] && out.size()==2,"thread fence");
        check(obs(b,2,1,true,true,false,ids,labels,selected),"new child only");
        b.close();
        check(out.size()==3,"no extra deliveries");
        System.out.println("CP_QA_DETAIL_PREVIEW_WITNESS_PASS checks="+n+" deliveries="+out.size());
    }
}
