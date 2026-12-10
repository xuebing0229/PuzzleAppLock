#include "puzzle.h"
#include <stdio.h>
#define CHECK(x) do {if(!(x)){fprintf(stderr,"failed: %s\n",#x);return 1;}}while(0)
int main(void){
 int32_t offsets[9]={0,0,0,0,0,0,0,0,0},out[9],cats[12]={0,1,2,0,2,1,2,0,1,2,2,0};
 CHECK(!puzzle_draw(8,offsets,out)); CHECK(puzzle_draw(12,offsets,out));
 for(int i=0;i<9;i++){CHECK(out[i]>=0&&out[i]<12);for(int j=0;j<i;j++)CHECK(out[i]!=out[j]);}
 int answer=puzzle_answer(cats,out);
 for(int i=0;i<9;i++)CHECK(((answer>>i)&1)==(cats[out[i]]!=2));
 CHECK(puzzle_matches(answer,answer));CHECK(!puzzle_matches(answer,answer^1));
 CHECK(puzzle_matches(0,0));CHECK(puzzle_matches(511,511));
 CHECK(puzzle_edge(10,0)==0&&puzzle_edge(10,1)==3&&puzzle_edge(10,2)==6&&puzzle_edge(10,3)==10);
 return 0;
}
