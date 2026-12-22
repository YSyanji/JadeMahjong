package mj;

import java.util.*;

final class Round {
    static final int TURN_TICKS=60*20;
    int discardSeconds(){
        return waiting||done?0:Math.max(0,(TURN_TICKS-ticks+19)/20);
    }
    static final String WIN="胡", PASS="过", PONG="碰", KONG="杠";
    static String wind(int s){return "东南西北".substring(s,s+1);}
    static String tile(int t){
        if(t>=27)return new String[]{"东风","南风","西风","北风","红中","发财","白板"}[t-27];
        return (t%9+1)+"万筒索".substring(t/9,t/9+1);
    }
    static final class Seat {
        final List<Integer> hand=new ArrayList<>(), river=new ArrayList<>();
        final List<List<Integer>> open=new ArrayList<>();
        int count(int t){return Collections.frequency(hand,t);}
        boolean wins(int extra){
            int[] c=new int[34];
            for(int t:hand)c[t]++;
            if(extra>=0)c[extra]++;
            if(hand.size()+(extra>=0?1:0)!=14-3*open.size())return false;
            if(open.isEmpty() && Arrays.stream(c).filter(n->n==2).count()==7)return true;
            for(int i=0;i<34;i++)if(c[i]>=2){
                c[i]-=2;
                if(groups(c))return true;
                c[i]+=2;
            }
            return false;
        }
        static boolean groups(int[] c){
            for(int i=0;i<34;i++)if(c[i]>0){
                if(c[i]>=3){
                    c[i]-=3;
                    if(groups(c))return true;
                    c[i]+=3;
                }
                if(i<27&&i%9<7&&c[i+1]>0&&c[i+2]>0){
                    c[i]--;c[i+1]--;c[i+2]--;
                    if(groups(c))return true;
                    c[i]++;c[i+1]++;c[i+2]++;
                }
                return false;
            }
            return true;
        }
        int weakest(){
            int low=100, pick=0;
            for(int i=0;i<hand.size();i++){
                int t=hand.get(i),score=count(t)*6;
                if(t<27)for(int k=-2;k<=2;k++)
                    if(t+k>=0&&(t+k)/9==t/9&&count(t+k)>0)score+=3-Math.abs(k);
                if(score<low){low=score;pick=i;}
            }
            return pick;
        }
    }
    final Seat[] seats={new Seat(),new Seat(),new Seat(),new Seat()};
    final List<Integer> wall=new ArrayList<>();
    final String[] replies=new String[4];
    int turn, last=-1, lastBy=-1, ticks;
    boolean waiting, done;
    String news="";
    Round(){
        for(int i=0;i<136;i++)wall.add(i%34);
        Collections.shuffle(wall);
        for(int i=0;i<13;i++)for(Seat s:seats)s.hand.add(wall.removeLast());
        for(Seat s:seats)Collections.sort(s.hand);
        draw();
    }
    void draw(){
        waiting=false;ticks=0;
        if(wall.isEmpty()){done=true;news="流局";return;}
        seats[turn].hand.add(wall.removeLast());
    }
    List<String> choices(int s){
        List<String> a=new ArrayList<>();
        Seat p=seats[s];
        if(done)return a;
        if(!waiting){
            if(turn!=s)return a;
            if(p.wins(-1))a.add(WIN);
            if(!wall.isEmpty())for(int t:new LinkedHashSet<>(p.hand)){
                if(p.count(t)==4)a.add("暗杠"+tile(t));
                for(var m:p.open)if(m.size()==3&&Collections.frequency(m,t)==3)a.add("补杠"+tile(t));
            }
        }else if(turn!=s&&replies[s]==null){
            if(p.wins(last))a.add(WIN);
            if(p.count(last)==3&&!wall.isEmpty())a.add(KONG);
            if(p.count(last)>=2)a.add(PONG);
            if(s==(turn+1)%4&&last<27)for(int i=last-2;i<=last;i++){
                if(i<0||i/9!=last/9||i%9>6)continue;
                boolean ok=true;
                for(int j=i;j<i+3;j++)if(j!=last&&!p.hand.contains(j))ok=false;
                if(ok)a.add("吃"+(i%9+1)+(i%9+2)+(i%9+3));
            }
            if(!a.isEmpty())a.add(PASS);
        }
        return a;
    }
    void discard(int index){
        Seat p=seats[turn];
        last=p.hand.remove(index);
        lastBy=turn;
        p.river.add(last);
        Collections.sort(p.hand);
        news=wind(turn)+" 打 "+tile(last);
        waiting=true;ticks=0;
        Arrays.fill(replies,null);
    }
    void act(int s,String action){
        if(!choices(s).contains(action))return;
        if(waiting){replies[s]=action;return;}
        if(action.equals(WIN)){done=true;news=wind(s)+" 自摸";return;}
        Seat p=seats[s];
        int t=p.hand.stream().filter(i->action.endsWith(tile(i))).findFirst().orElseThrow();
        if(action.startsWith("暗")){
            p.hand.removeIf(i->i==t);
            p.open.add(new ArrayList<>(Collections.nCopies(4,t)));
        }else{
            p.hand.remove(Integer.valueOf(t));
            for(var m:p.open)if(m.size()==3&&Collections.frequency(m,t)==3){m.add(t);break;}
        }
        Collections.sort(p.hand);
        news=wind(s)+" "+action;
        draw();
    }
    void resolve(){
        int best=0,who=-1;
        for(int d=1;d<=3;d++){
            int s=(turn+d)%4;
            String a=replies[s];
            int rank=a==null||a.equals(PASS)?0:a.equals(WIN)?3:a.startsWith("吃")?1:2;
            if(rank>best){best=rank;who=s;}
        }
        if(best==0){turn=(turn+1)%4;draw();return;}
        seats[turn].river.removeLast();
        Seat p=seats[who];
        String action=replies[who];
        waiting=false;ticks=0;
        if(best==3){
            p.hand.add(last);done=true;
            news=wind(who)+" 胡 "+tile(last)+" · "+wind(turn)+" 点炮";return;
        }
        turn=who;
        List<Integer> group=new ArrayList<>();
        if(best==1){
            int first=last/9*9+action.charAt(1)-'1';
            for(int i=first;i<first+3;i++)group.add(i);
        }else group.addAll(Collections.nCopies(action.equals(KONG)?4:3,last));
        p.hand.add(last);
        for(Integer t:group)p.hand.remove(t);
        p.open.add(group);
        news=wind(turn)+" "+action+" "+tile(last);
        if(action.equals(KONG))draw();
    }
    boolean tick(boolean[] human){
        if(done)return false;
        ticks++;
        if(waiting){
            if(ticks<15)return false;
            boolean pending=false;
            for(int s=0;s<4;s++){
                var options=choices(s);
                if(options.isEmpty())continue;
                if(human[s]&&ticks<200)pending=true;
                else replies[s]=human[s]||options.getFirst().startsWith("吃")?PASS:options.getFirst();
            }
            if(pending)return false;
            resolve();return true;
        }
        if(ticks<(human[turn]?TURN_TICKS:27))return false;
        var options=choices(turn);
        if(!options.isEmpty())act(turn,options.getFirst());
        else discard(seats[turn].weakest());
        return true;
    }
}
