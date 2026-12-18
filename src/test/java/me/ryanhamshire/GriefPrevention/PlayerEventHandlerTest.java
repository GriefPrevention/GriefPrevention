package me.ryanhamshire.GriefPrevention;

import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.block.BlockFace;
import org.bukkit.block.data.type.EndPortalFrame;
import org.bukkit.entity.Player;
import org.bukkit.event.block.Action;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import java.util.Collections;
import java.util.HashSet;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/**
 * Regression tests for the end portal duplication reported in #2684.
 *
 * <p>The eye that completes a ring makes vanilla break the nine blocks in the opening,
 * dropping them, before the opening is filled with portal blocks. If that change is only
 * cancelled afterwards because part of the portal is inside a claim, the server restores
 * the blocks but the drops stay (on Spigot, and on Paper builds without the fix for
 * leaked drops of reverted block changes), so a shulker box in the opening ends up both
 * placed and dropped as an item. The eye itself has to be refused up front whenever the
 * player may not build in every block of the opening it would complete.
 */
public class PlayerEventHandlerTest
{
    private static final int Y = 64;

    private record FramePos(int x, int y, int z)
    {
    }

    @AfterEach
    void clearPlugin()
    {
        GriefPrevention.instance = null;
    }

    @Test
    void lastEyeIsRefusedWhenThePortalWouldReachIntoAClaimTheyCannotBuildIn()
    {
        Fixture fixture = new Fixture();
        fixture.claimEastOf(2);

        assertTrue(fixture.fillLastFrame(1, 3).isCancelled());
    }

    @Test
    void buildTrustInTheClaimLetsThePortalOpen()
    {
        Fixture fixture = new Fixture();
        fixture.claimEastOf(2);
        fixture.trust();

        assertFalse(fixture.fillLastFrame(1, 3).isCancelled());
    }

    @Test
    void anEyeThatLeavesAnotherFrameEmptyIsOnlyCheckedAtItsFrame()
    {
        Fixture fixture = new Fixture();
        fixture.claimEastOf(2);
        fixture.eyed.remove(new FramePos(-1, Y, 1));

        assertFalse(fixture.fillLastFrame(1, 3).isCancelled());
    }

    @Test
    void unclaimedOpeningsAreLeftToVanilla()
    {
        Fixture fixture = new Fixture();

        assertFalse(fixture.fillLastFrame(1, 3).isCancelled());
    }

    @Test
    void aFrameInsideTheClaimStillNeedsBuildTrust()
    {
        Fixture fixture = new Fixture();
        fixture.claimEastOf(3);

        assertTrue(fixture.fillLastFrame(3, 1).isCancelled());
    }

    @Test
    void lastEyeOnAnySideIsRefusedWhenTheOpeningIsClaimed()
    {
        for (FramePos last : Fixture.ring())
        {
            Fixture fixture = new Fixture();
            // Claim covers the opening and the east/north sides, not the clicked frame sides in general;
            // deny building everywhere in the opening regardless of which frame is filled last.
            fixture.denyOpeningOnly(last);

            assertTrue(fixture.fillLastFrame(last.x(), last.z()).isCancelled(), "last eye at " + last);
        }
    }

    private static final class Fixture
    {
        private final World world = mock(World.class);
        private final Player player = mock(Player.class);
        private final GriefPrevention plugin = mock(GriefPrevention.class);
        private final PlayerEventHandler handler;
        /** Frames around the opening 0..2 x 0..2 that hold an eye. */
        private final Set<FramePos> eyed = new HashSet<>(ring());
        private int claimMinX = Integer.MAX_VALUE;
        private boolean trusted = false;
        private FramePos allowedFrame = null;

        private Fixture()
        {
            DataStore dataStore = mock(DataStore.class);
            when(dataStore.loadBannedWords()).thenReturn(Collections.emptyList());
            plugin.dataStore = dataStore;
            GriefPrevention.instance = plugin;

            when(plugin.allowBuild(eq(player), any(Location.class), any(Material.class))).thenAnswer(call ->
            {
                if (trusted) return null;
                Location location = call.getArgument(1);
                if (allowedFrame != null)
                {
                    boolean opening = location.getBlockX() >= 0 && location.getBlockX() <= 2
                            && location.getBlockZ() >= 0 && location.getBlockZ() <= 2;
                    return opening ? "no build trust" : null;
                }
                return location.getBlockX() >= claimMinX ? "no build trust" : null;
            });

            when(world.getBlockAt(anyInt(), anyInt(), anyInt())).thenAnswer(call -> block(
                    call.getArgument(0), call.getArgument(1), call.getArgument(2)));

            this.handler = new PlayerEventHandler(dataStore, plugin);
        }

        private static Set<FramePos> ring()
        {
            Set<FramePos> frames = new HashSet<>();
            for (int i = 0; i < 3; i++)
            {
                frames.add(new FramePos(i, Y, -1));
                frames.add(new FramePos(i, Y, 3));
                frames.add(new FramePos(-1, Y, i));
                frames.add(new FramePos(3, Y, i));
            }
            return frames;
        }

        private void claimEastOf(int minX)
        {
            this.claimMinX = minX;
        }

        private void trust()
        {
            this.trusted = true;
        }

        private void denyOpeningOnly(FramePos clickedFrame)
        {
            this.allowedFrame = clickedFrame;
        }

        private PlayerInteractEvent fillLastFrame(int x, int z)
        {
            eyed.remove(new FramePos(x, Y, z));
            PlayerInteractEvent event = new PlayerInteractEvent(player, Action.RIGHT_CLICK_BLOCK,
                    new ItemStack(Material.ENDER_EYE), block(x, Y, z), BlockFace.UP, EquipmentSlot.HAND);
            handler.onEndPortalFrameInteract(event);
            return event;
        }

        private Block block(int x, int y, int z)
        {
            Block block = mock(Block.class);
            when(block.getWorld()).thenReturn(world);
            when(block.getX()).thenReturn(x);
            when(block.getY()).thenReturn(y);
            when(block.getZ()).thenReturn(z);
            when(block.getLocation()).thenReturn(new Location(world, x, y, z));
            boolean ringFrame = y == Y && ((x >= 0 && x <= 2 && (z == -1 || z == 3)) || (z >= 0 && z <= 2 && (x == -1 || x == 3)));
            if (ringFrame)
            {
                EndPortalFrame data = mock(EndPortalFrame.class);
                when(data.hasEye()).thenReturn(eyed.contains(new FramePos(x, y, z)));
                when(block.getType()).thenReturn(Material.END_PORTAL_FRAME);
                when(block.getBlockData()).thenReturn(data);
            }
            else
            {
                when(block.getType()).thenReturn(Material.SHULKER_BOX);
            }
            return block;
        }
    }
}
