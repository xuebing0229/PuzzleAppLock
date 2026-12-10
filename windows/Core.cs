using System;
using System.Runtime.InteropServices;
using System.Security.Cryptography;
namespace PuzzleAppLock {
 internal static class Core {
  [DllImport("puzzle.dll",CallingConvention=CallingConvention.Cdecl)] private static extern int puzzle_draw(int count,int[] offsets,[Out]int[] output);
  [DllImport("puzzle.dll",CallingConvention=CallingConvention.Cdecl)] private static extern int puzzle_answer(int[] categories,int[] indices);
  [DllImport("puzzle.dll",CallingConvention=CallingConvention.Cdecl)] private static extern int puzzle_matches(int answer,int selection);
  [DllImport("puzzle.dll",CallingConvention=CallingConvention.Cdecl)] internal static extern int puzzle_edge(int length,int edge);
  internal static int[] Draw(int count) {
   if(count<9) throw new InvalidOperationException("至少需要9个素材图块");
   var offsets=new int[9];var output=new int[9];
   using(var rng=RandomNumberGenerator.Create()){
    var bytes=new byte[4];
    for(int i=0;i<9;i++){uint n=(uint)(count-i),v; ulong limit=(1UL<<32)/n*n;do{rng.GetBytes(bytes);v=BitConverter.ToUInt32(bytes,0);}while(v>=limit);offsets[i]=(int)(v%n);}
   }
   if(puzzle_draw(count,offsets,output)!=1)throw new InvalidOperationException("出题失败");return output;
  }
  internal static int Answer(int[] cats,int[] idx)=>puzzle_answer(cats,idx);
  internal static bool Matches(int a,int b)=>puzzle_matches(a,b)==1;
 }
}
