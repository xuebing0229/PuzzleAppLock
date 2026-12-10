#include "puzzle.h"
#include <stdio.h>
#include <stdlib.h>
#define CHECK(x) do {if(!(x)){fprintf(stderr,"failed: %s\n",#x);return 1;}}while(0)

int main(void){
    int32_t portraits[18],items[3]={18,19,20},cats[22],out[9],offsets[PUZZLE_OFFSETS]={0};
    for(int i=0;i<18;i++){portraits[i]=i;cats[i]=0;}
    for(int i=18;i<21;i++)cats[i]=1;
    cats[21]=2;
    CHECK(!puzzle_draw(0,portraits,3,items,offsets,out));
    CHECK(!puzzle_draw(2,portraits,1,items,offsets,out));
    for(int item_count=2;item_count<=3;item_count++){
        for(int group=0;group<2;group++){
            for(int ratio=0;ratio<2;ratio++){
                for(int trial=0;trial<200;trial++){
                    offsets[0]=group;offsets[1]=ratio;
                    for(int i=0;i<7;i++) offsets[2+i]=rand()%(9-i);
                    for(int i=0;i<3;i++) offsets[9+i]=i<item_count?rand()%(item_count-i):0;
                    for(int i=0;i<9;i++) offsets[12+i]=rand()%(9-i);
                    CHECK(puzzle_draw(2,portraits,item_count,items,offsets,out));
                    int count=0,answer=puzzle_answer(cats,out);
                    for(int i=0;i<9;i++){
                        CHECK(out[i]>=0&&out[i]<18+item_count);
                        for(int j=0;j<i;j++)CHECK(out[i]!=out[j]);
                        if(cats[out[i]]==0){CHECK(out[i]/9==group);count++;}
                        CHECK(((answer>>i)&1)==(cats[out[i]]==0));
                        CHECK(!puzzle_matches(answer,answer^(1<<i)));
                    }
                    CHECK(count==(item_count==2?7:6+ratio));
                    CHECK(puzzle_matches(answer,answer));
                    CHECK(!puzzle_matches(answer,0)&&!puzzle_matches(answer,511));
                }
            }
        }
    }
    offsets[0]=2;
    CHECK(!puzzle_draw(2,portraits,3,items,offsets,out));
    CHECK(puzzle_edge(10,0)==0&&puzzle_edge(10,1)==3&&puzzle_edge(10,2)==6&&puzzle_edge(10,3)==10);
    puts("1600 grouped challenge cases passed");
    return 0;
}
