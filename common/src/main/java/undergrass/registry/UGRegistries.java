package undergrass.registry;

import dev.architectury.registry.registries.DeferredRegister;
import dev.architectury.registry.registries.RegistrySupplier;
import net.minecraft.core.particles.ParticleType;
import net.minecraft.core.particles.SimpleParticleType;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.properties.BlockSetType;
import undergrass.ExampleMod;
import undergrass.block.ShrinkDoorBlock;
import undergrass.block.ShrinkGrassBlock;
import undergrass.block.PollenBlock;
import undergrass.blockentity.PollenBlockEntity;
import undergrass.blockentity.ShrinkGrassBlockEntity;
import undergrass.entity.PollenSprite;
import undergrass.item.PollenBottleItem;
import undergrass.item.PollenSpriteBottleItem;

public final class UGRegistries {
    private UGRegistries() {
    }

    public static final DeferredRegister<Block> BLOCKS =
            DeferredRegister.create(ExampleMod.MOD_ID, Registries.BLOCK);
    public static final DeferredRegister<Item> ITEMS =
            DeferredRegister.create(ExampleMod.MOD_ID, Registries.ITEM);
    public static final DeferredRegister<BlockEntityType<?>> BLOCK_ENTITIES =
            DeferredRegister.create(ExampleMod.MOD_ID, Registries.BLOCK_ENTITY_TYPE);
    public static final DeferredRegister<ParticleType<?>> PARTICLE_TYPES =
            DeferredRegister.create(ExampleMod.MOD_ID, Registries.PARTICLE_TYPE);
    public static final DeferredRegister<EntityType<?>> ENTITY_TYPES =
            DeferredRegister.create(ExampleMod.MOD_ID, Registries.ENTITY_TYPE);

    // 只在玩家点过的那一株上出现，带方块实体用于持久化计数。
    public static final RegistrySupplier<ShrinkGrassBlock> SHRINK_GRASS = BLOCKS.register("shrink_grass",
            () -> new ShrinkGrassBlock(BlockBehaviour.Properties.of()
                    .noCollission()
                    .instabreak()
                    .sound(SoundType.GRASS)
                    .offsetType(BlockBehaviour.OffsetType.XZ)));

    // 维度入口的门；这一版只做普通门，不含传送逻辑。
    public static final RegistrySupplier<ShrinkDoorBlock> SHRINK_DOOR = BLOCKS.register("shrink_door",
            () -> new ShrinkDoorBlock(BlockBehaviour.Properties.of()
                    .strength(3.0F)
                    .sound(SoundType.WOOD)
                    .noOcclusion(), BlockSetType.OAK));

    // 门的物品形态：按原版门惯例，破坏下半格掉落它本身。不提供合成配方。
    public static final RegistrySupplier<BlockItem> SHRINK_DOOR_ITEM = ITEMS.register("shrink_door",
            () -> new BlockItem(SHRINK_DOOR.get(), new Item.Properties()));

    public static final RegistrySupplier<BlockEntityType<ShrinkGrassBlockEntity>> SHRINK_GRASS_BE =
            BLOCK_ENTITIES.register("shrink_grass", () -> BlockEntityType.Builder
                    .of(ShrinkGrassBlockEntity::new, SHRINK_GRASS.get())
                    .build(null));

    // 花粉方块：不可破坏（strength -1）、可被放置直接替换、有重力（FallingBlock）。
    public static final RegistrySupplier<PollenBlock> POLLEN = BLOCKS.register("pollen",
            () -> new PollenBlock(BlockBehaviour.Properties.of()
                    .strength(-1.0F)
                    .replaceable()));

    // 巢内占用数据（原版蜂巢 Bees 列表口径），随花粉瓶可逆搬运。
    public static final RegistrySupplier<BlockEntityType<PollenBlockEntity>> POLLEN_BE =
            BLOCK_ENTITIES.register("pollen", () -> BlockEntityType.Builder
                    .of(PollenBlockEntity::new, POLLEN.get())
                    .build(null));

    public static final RegistrySupplier<PollenBottleItem> POLLEN_BOTTLE = ITEMS.register("pollen_bottle",
            () -> new PollenBottleItem(new Item.Properties()));

    public static final RegistrySupplier<SimpleParticleType> SHRINK_SPORE =
            PARTICLE_TYPES.register("shrink_spore", () -> new SimpleParticleType(false) {});

    /**
     * 花粉尘埃：四种场合各一个粒子类型，共用同一张 pollen_dust 贴图，
     * 客户端按场合给不同运动参数（见 PollenDustFx.Mode）。
     */
    public static final RegistrySupplier<SimpleParticleType> POLLEN_DUST =
            PARTICLE_TYPES.register("pollen_dust", () -> new SimpleParticleType(false) {});
    public static final RegistrySupplier<SimpleParticleType> POLLEN_DUST_BOTTLE =
            PARTICLE_TYPES.register("pollen_dust_bottle", () -> new SimpleParticleType(false) {});
    public static final RegistrySupplier<SimpleParticleType> POLLEN_DUST_POUR =
            PARTICLE_TYPES.register("pollen_dust_pour", () -> new SimpleParticleType(false) {});
    public static final RegistrySupplier<SimpleParticleType> POLLEN_DUST_STEP =
            PARTICLE_TYPES.register("pollen_dust_step", () -> new SimpleParticleType(false) {});

    // 花粉精灵实体：小体型飞行生物，行为契约见 README。模型/贴图独立复制自悦灵外观。
    public static final RegistrySupplier<EntityType<PollenSprite>> POLLEN_SPRITE =
            ENTITY_TYPES.register("pollen_sprite", () -> EntityType.Builder
                    .of(PollenSprite::new, MobCategory.AMBIENT)
                    .sized(0.35F, 0.6F)
                    .build("pollen_sprite"));

    /** 瓶装花粉精灵：驯服精灵才能直接装，发光 10（手持光表例外档）。 */
    public static final RegistrySupplier<PollenSpriteBottleItem> POLLEN_SPRITE_BOTTLE =
            ITEMS.register("pollen_sprite_bottle",
                    () -> new PollenSpriteBottleItem(new Item.Properties()));

    public static void init() {
        BLOCKS.register();
        ITEMS.register();
        BLOCK_ENTITIES.register();
        PARTICLE_TYPES.register();
        ENTITY_TYPES.register();
    }
}
