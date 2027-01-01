package me.ryanhamshire.GriefPrevention;

import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.block.BlockFace;
import org.bukkit.block.data.type.Slab;
import org.bukkit.entity.Player;
import org.bukkit.event.player.PlayerBucketEmptyEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class PlayerEventHandlerTest
{
    @ParameterizedTest
    @ValueSource(booleans = {false, true})
    void checkBuildAtBucketDestination(boolean sneaking)
    {
        GriefPrevention plugin = mock(GriefPrevention.class);
        plugin.dataStore = mock(DataStore.class);
        World world = mock(World.class);
        when(plugin.claimsEnabledForWorld(world)).thenReturn(true);

        Block clicked = mock(Block.class);
        Block adjacent = mock(Block.class);
        when(clicked.getBlockData()).thenReturn(mock(Slab.class));
        when(clicked.getWorld()).thenReturn(world);
        when(clicked.getRelative(BlockFace.EAST)).thenReturn(adjacent);
        when(clicked.getLocation()).thenReturn(new Location(world, 0, 64, 0));
        when(adjacent.getWorld()).thenReturn(world);
        when(adjacent.getLocation()).thenReturn(new Location(world, 1, 64, 0));

        Player player = mock(Player.class);
        when(player.isSneaking()).thenReturn(sneaking);
        when(plugin.allowBuild(eq(player), any(Location.class), eq(Material.WATER))).thenReturn("Denied");
        Block destination = sneaking ? adjacent : clicked;
        PlayerBucketEmptyEvent event = new PlayerBucketEmptyEvent(player, destination, clicked,
                BlockFace.EAST, Material.WATER_BUCKET, null, EquipmentSlot.HAND);

        new PlayerEventHandler(plugin.dataStore, plugin).onPlayerBucketEmpty(event);

        verify(plugin).allowBuild(player, destination.getLocation(), Material.WATER);
        assertTrue(event.isCancelled());
    }
}
