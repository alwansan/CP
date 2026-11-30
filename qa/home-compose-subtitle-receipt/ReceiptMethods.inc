
    private final java.util.ArrayList<String> subtitleCaptureReceipts=new java.util.ArrayList<>();
    private static final String[] SUBTITLE_CAPTURE_LABELS={"legacy-profile","legacy-list","legacy-subtitles","legacy-list-return","legacy-account-return","legacy-home-return","mounted","compose-profile","compose-list","compose-subtitles","compose-list-return","compose-account-return","compose-home-return","rollback"};
    private static final String SUBTITLE_RECEIPTS_PASS="CP_HOME_SUBTITLE_CAPTURE_RECEIPTS_PASS count=14";
    private Activity subtitleCaptureActivity(String component)throws Exception{
        final Activity[] out={null};
        onMainChecked(()->{
            boolean home=HOME_DOCK_ACTIVITY.equals(component);
            require(home||SETTINGS_ACTIVITY.equals(component),"bounded capture component");
            Activity a=home?subtitleHome.resumed.get():subtitleSettings.resumed.get();
            require(a!=null&&component.equals(a.getClass().getName())&&a.hasWindowFocus()&&!a.isFinishing()&&!a.isDestroyed(),"actual focused capture activity");
            out[0]=a;
        });
        return out[0];
    }
    private void subtitleReceipt(String label,String component,Activity before,long begin,String path)throws Exception{
        // The screenshot and both original obstruction/focus checks have completed.
        Activity after=subtitleCaptureActivity(component);
        require(before==after,"same activity before and after capture");
        int index=subtitleCaptureReceipts.size();
        require(index<SUBTITLE_CAPTURE_LABELS.length&&SUBTITLE_CAPTURE_LABELS[index].equals(label),"exact ordered capture receipt");
        String[] digest=shell("sha256sum "+path).trim().split("\\s+");
        require(digest.length==2&&digest[0].matches("[0-9a-f]{64}")&&digest[1].equals(path),"actual device screenshot digest");
        String count=shell("stat -c %s "+path).trim();
        require(count.matches("[1-9][0-9]{0,8}"),"actual device screenshot byte count");
        long finish=SystemClock.elapsedRealtimeNanos();
        require(begin>0&&finish>begin,"positive capture interval");
        require(Log.i(TAG,"CP_HOME_SUBTITLE_CAPTURE_CLEAR label="+label)>0,"capture log accepted");
        String row="CP_HOME_SUBTITLE_CAPTURE_RECEIPT seq="+(index+1)+" label="+label+
            " component="+(HOME_DOCK_ACTIVITY.equals(component)?"home":"settings")+" activity="+nestedId(after)+
            " beforeNs="+begin+" afterNs="+finish+" bytes="+count+" sha256="+digest[0]+" postFocus=true";
        require(Log.i(TAG,row)>0,"capture receipt log accepted");
        subtitleCaptureReceipts.add(row);
    }
