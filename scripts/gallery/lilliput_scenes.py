#!/usr/bin/env python3
"""The scenes of Lilliput's store pictures 7 and 8 as plan files of GalleryShots commands (docs/status/R12-gallery.md).

  scripts/gallery/lilliput_scenes.py      writes lilliput-07-build.plan and lilliput-08-build.plan beside itself

Normal blocks with setblock and fill, scaled ones with the mod's own /lilliput_unbound place <lattice> <x y z> <block>.
"""
import os


def falls():
    """Picture 7: one rock face with a waterfall and a lava fall into their basins, 11 x 6 cells, at normal size and the
    same cells again at 1/8 in front of it."""
    def cells():
        o=[]
        rim=lambda x,z:(x in(0,5,10) or z==5)
        for x in range(11):
            for z in range(0,6):
                if z<=1: o.append((x,-1,z,"stone"))
                elif rim(x,z): o.append((x,-1,z,"cobblestone"))
                else: o.append((x,-1,z,"water" if x<5 else "lava"))
            for z in (0,1):
                for y in range(4):
                    notch=z==1 and y==3 and x in(2,3,7,8)
                    b=("water" if x<5 else "lava") if notch else ("grass_block" if y==3 else ("mossy_cobblestone" if (x*5+y*3+z)%7==0 else "cobblestone" if (x*3+y*5)%4==0 else "stone"))
                    o.append((x,y,z,b))
        # the fluids last, so the rock is there to hold them
        return [c for c in o if c[3] not in("water","lava")]+[c for c in o if c[3] in("water","lava")]
    BX,BZ=-268,-351          # normal: x -268..-258, z -351..-346
    MX,MZ=-263.125,-345.0    # 1/8
    out=[f"qcmd fill {BX-3} 72 {BZ-3} {BX+14} 80 -340 minecraft:air", f"qcmd fill {BX} 70 {BZ} {BX+10} 70 {BZ+5} minecraft:stone"]
    for x,y,z,b in cells(): out.append(f"qcmd setblock {BX+x} {72+y} {BZ+z} minecraft:{b}")
    for x,y,z,b in cells(): out.append(f"qcmd lilliput_unbound place -3 {MX+(x+.5)/8:.4f} {72+(y+.5)/8:.4f} {MZ+(z+.5)/8:.4f} minecraft:{b} true")
    return out


def room():
    """Picture 8: a normal room with a table and a chair of 1/4 blocks, a castle of 1/8 blocks on the table, a 1/8 cherry
    bonsai and a shelf of 1/4 and 1/8 chests, barrels, books and flower pots."""
    o=[]
    def c(s): o.append("qcmd "+s)
    def fill(a,b,bl): c(f"fill {a[0]} {a[1]} {a[2]} {b[0]} {b[1]} {b[2]} minecraft:{bl}")
    def setb(x,y,z,bl): c(f"setblock {x} {y} {z} minecraft:{bl}")
    def P(k,ox,oy,oz):
        s=2.0**k
        return lambda x,y,z,bl: c(f"lilliput_unbound place {k} {ox+(x+.5)*s:.4f} {oy+(y+.5)*s:.4f} {oz+(z+.5)*s:.4f} minecraft:{bl} true")
    # the normal room: x -237..-228, z -352..-345, open to the south
    fill((-242,72,-356),(-223,82,-338),"air")
    fill((-238,71,-353),(-227,71,-344),"spruce_planks")
    fill((-238,72,-353),(-227,75,-353),"birch_planks")
    fill((-238,72,-352),(-238,75,-345),"birch_planks"); fill((-227,72,-352),(-227,75,-345),"birch_planks")
    for x in (-238,-227):
        for z in (-353,-345): fill((x,72,z),(x,75,z),"dark_oak_log")
    fill((-237,75,-353),(-228,75,-353),"stripped_dark_oak_log[axis=x]")
    fill((-238,76,-353),(-227,76,-344),"dark_oak_planks")
    fill((-237,76,-352),(-228,76,-345),"glowstone")
    fill((-237,73,-353),(-236,74,-353),"glass")
    for x in (-237,-236): setb(x,72,-352,"bookshelf")
    setb(-235,72,-352,"barrel[facing=south]")
    for x in (-235,-229): setb(x,75,-351,"lantern[hanging=true]")
    # the table and a chair of 1/4 blocks
    t=P(-2,-234,72,-350)
    for x in range(12):
        for z in range(8): t(x,3,z,"dark_oak_planks")
    for x in (0,11):
        for z in (0,7):
            for y in range(3): t(x,y,z,"stripped_dark_oak_log")
    h=P(-2,-235.25,72,-349.5)
    for x in (0,2):
        for z in (0,2):
            for y in (0,1): h(x,y,z,"spruce_fence")
    for x in range(3):
        for z in range(3): h(x,2,z,"spruce_slab[type=bottom]")
    for z in range(3):
        h(-1,2,z,"spruce_planks"); h(-1,3,z,"spruce_planks"); h(-1,4,z,"spruce_planks"); h(-1,5,z,"spruce_slab[type=bottom]")
    for z in (0,2): 
        for y in (0,1): h(-1,y,z,"spruce_fence")
    # the castle of 1/8 blocks, 20 x 16 cells
    k=P(-3,-233.75,73,-350)
    def br(x,y,z): return "mossy_stone_bricks" if (x*7+y*5+z*3)%13==0 else "cracked_stone_bricks" if (x*3+y*11+z*5)%17==0 else "stone_bricks"
    water=[]
    for x in range(20):
        for z in range(16):
            if x in(0,19) or z in(0,15): k(x,0,z,"spruce_planks" if z==15 and x in(9,10) else "cobblestone")
            elif x in(1,18) or z in(1,14):
                if z==14 and x in(9,10): k(x,0,z,"spruce_planks")
                else: water.append((x,0,z))
            else: k(x,0,z,"dirt_path" if x in(9,10) and z>8 else "grass_block")
    def roof(x0,z0,n,y):
        r="waxed_oxidized_cut_copper"
        while n>0:
            for x in range(n):
                for z in range(n):
                    X,Z=x0+x,z0+z; N,Sx,W,E=z==0,z==n-1,x==0,x==n-1
                    if not(N or Sx or W or E): k(X,y,Z,r); continue
                    if N: f,s="south","outer_left" if W else "outer_right" if E else "straight"
                    elif Sx: f,s="north","outer_right" if W else "outer_left" if E else "straight"
                    else: f,s=("east" if W else "west"),"straight"
                    k(X,y,Z,f"{r}_stairs[facing={f},half=bottom,shape={s}]")
            x0+=1; z0+=1; n-=2; y+=1
        return y
    def box(x0,z0,n,m,y1,win=()):
        for y in range(1,y1+1):
            for x in range(n):
                for z in range(m):
                    if x in(0,n-1) or z in(0,m-1): k(x0+x,y,z0+z,"ochre_froglight" if (x,y) in win and z==m-1 else br(x0+x,y,z0+z))
    for x0 in (2,14):
        for z0 in (2,10):
            box(x0,z0,4,4,7,((1,5),(2,5)) if z0==10 else ())
            y=roof(x0,z0,4,8)
    for x in range(6,14):
        for y in range(1,5):
            if x in(9,10) and y<3: k(x,y,12,f"spruce_door[facing=north,half={'lower' if y==1 else 'upper'},hinge={'left' if x==9 else 'right'}]")
            else: k(x,y,12,br(x,y,12))
        if x in(6,8,11,13): k(x,5,12,"stone_bricks")
    for X in (3,16):
        for z in range(6,10):
            for y in range(1,5): k(X,y,z,br(X,y,z))
            if z%2==0: k(X,5,z,"stone_bricks")
    for x in (8,11): k(x,3,13,"wall_torch[facing=south]")
    box(7,3,6,6,10,((1,6),(1,7),(4,6),(4,7),(2,9),(3,9)))
    y=roof(7,3,6,11)
    k(9,y,5,"spruce_fence"); k(9,y+1,5,"spruce_fence"); k(10,y+1,5,"red_wool"); k(11,y+1,5,"red_wool")
    for x in (0,19): k(x,1,15,"lantern")
    for w in water: k(*w,"water")
    # the bonsai: a terracotta bowl, 1/8 cherry logs and leaves
    b=P(-3,-237.0+.5,73,-351.875)
    for x in range(7):
        for z in range(6):
            for y in range(2):
                edge=x in(0,6) or z in(0,5)
                if y==0 and (x in(0,6) and z in(0,5)): continue
                b(x,y,z,"terracotta" if edge or y==0 else "moss_block")
    for x,y,z in ((3,2,3),(3,3,3),(2,4,3),(2,5,3),(3,6,3),(3,7,3),(4,5,3),(5,6,3)): b(x,y,z,"cherry_log")
    trunk={(3,6,3),(3,7,3),(5,6,3),(2,5,3)}
    for cx,cy,cz,rx,ry,rz in ((3,8.3,3,3.4,1.9,2.9),(6.3,7,3,2.3,1.4,2.2),(-.3,6.4,3,2.2,1.4,2.2)):
        for x in range(-3,10):
            for y in range(5,12):
                for z in range(0,7):
                    if (x,y,z) in trunk: continue
                    if ((x-cx)/rx)**2+((y-cy)/ry)**2+((z-cz)/rz)**2<=1:
                        trunk.add((x,y,z)); b(x,y,z,"cherry_leaves[persistent=true,distance=1]")
    # the shelf: a board of 1/4 slabs on the back wall with 1/8 chests, barrels, books and flower pots
    s=P(-2,-231,74.25,-352)
    for x in range(12):
        for z in range(2): s(x,0,z,"spruce_slab[type=top]")
    d=P(-3,-231,74.5,-352)
    for x,bl in {1:"chest[facing=south]",4:"potted_cornflower",5:"barrel[facing=south]",6:"barrel[facing=south]",10:"potted_red_tulip"}.items(): s(x,1,1,bl)
    s(5,2,1,"barrel[facing=south]")
    for x,bl in {5:"chest[facing=south]",7:"lantern",15:"bookshelf",16:"bookshelf",17:"bookshelf",18:"bookshelf",22:"chest[facing=south]"}.items(): d(x,0,2,bl)
    d(15,1,2,"bookshelf"); d(16,1,2,"bookshelf"); d(18,1,2,"lantern")
    return o


if __name__ == "__main__":
    here = os.path.dirname(os.path.abspath(__file__))
    for name, scene in (("07", falls), ("08", room)):
        with open(os.path.join(here, f"lilliput-{name}-build.plan"), "w") as f:
            f.write(f"# The scene of picture {int(name)}, written by lilliput_scenes.py: change it there.\n")
            f.write("\n".join(scene()) + "\n")
