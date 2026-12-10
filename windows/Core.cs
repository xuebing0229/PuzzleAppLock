using System;
using System.Collections.Generic;
using System.IO;
using System.Linq;
using System.Runtime.InteropServices;
using System.Security.Cryptography;
namespace PuzzleAppLock {
 internal static class Core {
  [DllImport("puzzle.dll",CallingConvention=CallingConvention.Cdecl)] private static extern int puzzle_draw(int groupCount,int[] portraits,int itemCount,int[] items,int[] offsets,[Out]int[] output);
  [DllImport("puzzle.dll",CallingConvention=CallingConvention.Cdecl)] private static extern int puzzle_answer(int[] categories,int[] indices);
  [DllImport("puzzle.dll",CallingConvention=CallingConvention.Cdecl)] private static extern int puzzle_matches(int answer,int selection);
  [DllImport("puzzle.dll",CallingConvention=CallingConvention.Cdecl)] internal static extern int puzzle_edge(int length,int edge);
  static string TileName(Tile t)=>Path.GetFileNameWithoutExtension(t.Path);
  static int TileNumber(Tile t){var name=TileName(t);return int.TryParse(name.Substring(name.LastIndexOf('-')+1),out int number)?number:-1;}
  static int[][] PortraitGroups(IList<Tile> tiles)=>Enumerable.Range(0,tiles.Count)
   .Where(i=>tiles[i].Category==0&&TileName(tiles[i]).LastIndexOf('-')>=0)
   .GroupBy(i=>{var name=TileName(tiles[i]);return name.Substring(0,name.LastIndexOf('-'));})
   .Where(g=>g.Count()==9&&g.Select(i=>TileNumber(tiles[i])).OrderBy(n=>n).SequenceEqual(Enumerable.Range(0,9)))
   .Select(g=>g.ToArray()).ToArray();
  internal static bool Ready(IList<Tile> tiles)=>tiles.Count(t=>t.Category==1)>=2&&PortraitGroups(tiles).Length>0;
  internal static int[] Draw(IList<Tile> tiles) {
   var groups=PortraitGroups(tiles);var items=Enumerable.Range(0,tiles.Count).Where(i=>tiles[i].Category==1).ToArray();
   if(groups.Length==0||items.Length<2)throw new InvalidOperationException("请先导入至少1张人像和2张小物");
   var portraits=groups.SelectMany(g=>g).ToArray();var offsets=new int[21];var output=new int[9];
   using(var rng=RandomNumberGenerator.Create()){
    var bytes=new byte[4];
    int Next(int count){uint n=(uint)count,v;ulong limit=(1UL<<32)/n*n;do{rng.GetBytes(bytes);v=BitConverter.ToUInt32(bytes,0);}while(v>=limit);return (int)(v%n);}
    offsets[0]=Next(groups.Length);offsets[1]=Next(2);
    for(int i=0;i<7;i++)offsets[2+i]=Next(9-i);
    for(int i=0;i<Math.Min(3,items.Length);i++)offsets[9+i]=Next(items.Length-i);
    for(int i=0;i<9;i++)offsets[12+i]=Next(9-i);
   }
   if(puzzle_draw(groups.Length,portraits,items.Length,items,offsets,output)!=1)throw new InvalidOperationException("出题失败");return output;
  }
  internal static int Answer(int[] cats,int[] idx)=>puzzle_answer(cats,idx);
  internal static bool Matches(int a,int b)=>puzzle_matches(a,b)==1;
 }
}
