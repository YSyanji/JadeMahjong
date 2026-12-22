package mj;

import java.util.*;
import static mj.Round.*;

public class Test {
    static void check(Round r){
        int[] counts=new int[34];
        for(int i:r.wall)counts[i]++;
        for(int i=0;i<4;i++){
            Seat s=r.seats[i];
            for(int t:s.hand)counts[t]++;
            for(int t:s.river)counts[t]++;
            for(var m:s.open)for(int t:m)counts[t]++;
            if(!r.done)assert s.hand.size()+3*s.open.size()==13+(!r.waiting&&r.turn==i?1:0);
        }
        for(int n:counts)assert n==4;
    }
    public static void main(String[] args){
        Round clock=new Round();
        boolean[] people={true,true,true,true};
        for(int tick=0;tick<1200;tick++){
            assert clock.discardSeconds()==60-tick/20;
            boolean changed=clock.tick(people);
            assert changed==(tick==1199);
        }
        assert clock.discardSeconds()==0||clock.ticks==0;
        clock.done=true;
        assert clock.discardSeconds()==0;
        Seat p=new Seat();
        p.hand.addAll(List.of(0,0,0,1,2,3,9,10,11,18,19,20,27));
        assert p.wins(27)&&!p.wins(26);
        p.hand.clear();
        p.hand.addAll(List.of(0,0,3,3,5,5,9,9,15,15,30,30,33));
        assert p.wins(33);
        p.hand.clear();
        p.hand.addAll(List.of(7,8,9,11,12,13,18,19,20,31,31,31,32));
        assert !p.wins(32);
        Round a=new Round();
        a.seats[1].hand.clear();
        a.seats[1].hand.addAll(List.of(3,4));
        a.last=2;a.waiting=true;a.seats[0].river.add(2);
        a.act(1,"吃345");a.resolve();
        assert a.turn==1&&a.seats[1].open.getFirst().equals(List.of(2,3,4));
        boolean[] bots=new boolean[4];
        int wins=0;
        for(int n=0;n<1000;n++){
            Round r=new Round();
            int events=0;
            while(!r.done){
                check(r);
                assert ++events<400;
                if(r.waiting&&n%2==0){
                    for(int s=0;s<4;s++){
                        var options=r.choices(s);
                        if(!options.isEmpty())r.act(s,options.get(new Random().nextInt(options.size())));
                    }
                }
                r.ticks=1200;
                r.tick(bots);
            }
            check(r);
            if(!r.news.equals("流局"))wins++;
        }
        System.out.println("1000 rounds passed; wins: "+wins);
    }
}
