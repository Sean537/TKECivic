package top.ithink537.civic;
import com.sk89q.worldedit.math.BlockVector3;
import com.sk89q.worldedit.EditSession;
import com.sk89q.worldedit.world.block.BlockState;
import com.sk89q.worldedit.MaxChangedBlocksException;
import java.util.ArrayList;
public final class Plan {
    private final ArrayList<BlockVector3> points=new ArrayList<>();
    private boolean exceeded;
    public int changed;
    public boolean add(BlockVector3 v){
        if(points.size()>=300){exceeded=true;return false;}
        points.add(v);return true;
    }
    public int size(){return points.size();}
    public boolean isEmpty(){return points.isEmpty();}
    public void apply(EditSession edit,BlockState state)throws MaxChangedBlocksException{
        if(exceeded)throw new IllegalStateException("Over 300");
        for(var v:points)if(edit.setBlock(v,state))changed++;
    }
}
