package undergrass.entity;

import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.FluidTags;
import net.minecraft.util.RandomSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.control.FlyingMoveControl;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;
import undergrass.config.SpriteSettings;
import undergrass.light.LightSources;
import undergrass.light.bridge.LightCompat;
import undergrass.light.bridge.MinecraftLightBridge;
import undergrass.pollen.PollenDustFx;
import undergrass.pollen.SpriteNest;
import undergrass.registry.UGRegistries;

import java.util.EnumSet;

/**
 * 花粉精灵：悦灵同级的飞行小生物，行为契约见 README「花粉精灵行为设计」。
 *
 * 这一批先用 Goal 体系把闭环做实（夜行 / 盘旋 / 躲避 / 归巢 / 消散 / 重放 /
 * 入住 / 分裂 / 驯服 / 瓶装 / 声誉 / 光照）；悦灵的 brain/Activity 换轨留作后续。
 * 模型与贴图独立复制、不引用原版资源，见 pollen.client 包。
 */
public class PollenSprite extends PathfinderMob {
    public static final int LIGHT_ADULT = 15;
    public static final int LIGHT_JUVENILE = 7;

    private static final String TAG_TAMED = "undergrass_tamed";
    private static final String TAG_JUVENILE = "undergrass_juvenile";
    private static final String TAG_NEST = "undergrass_nest";
    private static final String TAG_GROWTH = "undergrass_growth";
    private static final String TAG_SPLIT_CD = "undergrass_split_cd";

    private boolean tamed;
    private boolean juvenile;
    private @Nullable BlockPos nestPos;
    private int growthTicks;
    private int splitCooldown;

    // 光照登记缓存：只有「跨格 / 换等级 / 换维度」才动表，静止零开销。
    private @Nullable String lightKey;
    private long lightPacked;
    private int lightLevel = -1;

    public PollenSprite(EntityType<? extends PollenSprite> type, Level level) {
        super(type, level);
        this.moveControl = new FlyingMoveControl(this, 20, true);
        this.setNoGravity(true);
        this.setPersistenceRequired();
    }

    /** 供巢数据层 / 分裂 / 瓶装构造实体用。 */
    public static PollenSprite spawnAt(ServerLevel level, Vec3 pos,
                                       boolean tamed, boolean juvenile,
                                       @Nullable BlockPos nest) {
        PollenSprite sprite = new PollenSprite(UGRegistries.POLLEN_SPRITE.get(), level);
        sprite.tamed = tamed;
        sprite.juvenile = juvenile;
        sprite.nestPos = nest;
        sprite.growthTicks = juvenile ? SpriteSettings.get().growthTicks : 0;
        sprite.setPos(pos);
        level.addFreshEntity(sprite);
        return sprite;
    }

    public static AttributeSupplier.Builder createAttributes() {
        return PathfinderMob.createMobAttributes()
                .add(Attributes.MAX_HEALTH, 8.0D)
                .add(Attributes.MOVEMENT_SPEED, 0.20D)
                .add(Attributes.FLYING_SPEED, 0.40D);
    }

    @Override
    protected void registerGoals() {
        goalSelector.addGoal(0, new AvoidGoal(this));
        goalSelector.addGoal(1, new CircleGoal(this));
        goalSelector.addGoal(2, new ReturnGoal(this));
        goalSelector.addGoal(3, new WanderGoal(this));
    }

    public boolean isTamed() {
        return tamed;
    }

    public boolean isJuvenile() {
        return juvenile;
    }

    public @Nullable BlockPos nestPos() {
        return nestPos;
    }

    public void setNest(@Nullable BlockPos pos) {
        this.nestPos = pos;
    }

    public int splitCooldown() {
        return splitCooldown;
    }

    public void resetSplitCooldown(int ticks) {
        this.splitCooldown = ticks;
    }

    /** 分裂产物是幼年：7 光、不可分裂，成长时长配置可调。 */
    public void markJuvenile() {
        this.juvenile = true;
        this.tamed = false;
        this.growthTicks = SpriteSettings.get().growthTicks;
    }

    /** 巢内占用 NBT：手写必要字段即可，PollenRelease 的 loadEntityRecursive 会读回。 */
    public CompoundTag nestData(String entityId) {
        CompoundTag tag = new CompoundTag();
        tag.putString("id", entityId);
        tag.putBoolean(TAG_TAMED, tamed);
        tag.putBoolean(TAG_JUVENILE, juvenile);
        tag.putInt(TAG_GROWTH, growthTicks);
        if (nestPos != null) {
            tag.putLong(TAG_NEST, nestPos.asLong());
        }
        return tag;
    }

    /** 巢内占用 NBT → 精灵实体（归巢 / 入住判定共用）。 */
    public static @Nullable PollenSprite fromNestData(ServerLevel level, BlockPos at, CompoundTag tag) {
        PollenSprite sprite = new PollenSprite(UGRegistries.POLLEN_SPRITE.get(), level);
        sprite.tamed = tag.getBoolean(TAG_TAMED);
        sprite.juvenile = tag.getBoolean(TAG_JUVENILE);
        sprite.growthTicks = tag.getInt(TAG_GROWTH);
        if (tag.contains(TAG_NEST)) {
            sprite.nestPos = BlockPos.of(tag.getLong(TAG_NEST));
        }
        sprite.setPos(at.getX() + 0.5D, at.getY() + 0.7D, at.getZ() + 0.5D);
        return sprite;
    }

    @Override
    public void addAdditionalSaveData(CompoundTag tag) {
        super.addAdditionalSaveData(tag);
        tag.putBoolean(TAG_TAMED, tamed);
        tag.putBoolean(TAG_JUVENILE, juvenile);
        tag.putInt(TAG_GROWTH, growthTicks);
        tag.putInt(TAG_SPLIT_CD, splitCooldown);
        if (nestPos != null) {
            tag.putLong(TAG_NEST, nestPos.asLong());
        }
    }

    @Override
    public void readAdditionalSaveData(CompoundTag tag) {
        super.readAdditionalSaveData(tag);
        tamed = tag.getBoolean(TAG_TAMED);
        juvenile = tag.getBoolean(TAG_JUVENILE);
        growthTicks = tag.getInt(TAG_GROWTH);
        splitCooldown = tag.getInt(TAG_SPLIT_CD);
        if (tag.contains(TAG_NEST)) {
            nestPos = BlockPos.of(tag.getLong(TAG_NEST));
        }
    }

    /* ---------------- 交互：驯服与瓶装 ---------------- */

    @Override
    @Override
    protected InteractionResult mobInteract(Player player, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);
        Level level = level();
        if (stack.is(Items.GLASS_BOTTLE)) {
            if (!tamed || level.isClientSide) {
                return InteractionResult.PASS; // 未驯服的只能连巢一起装
            }
            ItemStack bottle = new ItemStack(UGRegistries.POLLEN_SPRITE_BOTTLE.get());
            if (!player.getAbilities().instabuild) {
                stack.shrink(1);
            }
            if (stack.isEmpty()) {
                player.setItemInHand(hand, bottle);
            } else if (!player.getInventory().add(bottle)) {
                player.drop(bottle, false);
            }
            this.discard();
            return InteractionResult.SUCCESS;
        }
        if (isFeed(stack) && !tamed) {
            if (!level.isClientSide) {
                tamed = true;
                nestPos = null; // 驯服的不归巢、不进 Bees 占用层
                if (!player.getAbilities().instabuild) {
                    stack.shrink(1);
                }
            }
            return InteractionResult.SUCCESS;
        }
        return super.mobInteract(player, hand);
    }

    /** 问卷里「手持花粉／种子喂食」的落地口径：荧石粉作花粉，加四种原版种子。 */
    private static boolean isFeed(ItemStack stack) {
        return stack.is(Items.GLOWSTONE_DUST) || stack.is(Items.WHEAT_SEEDS)
                || stack.is(Items.MELON_SEEDS) || stack.is(Items.PUMPKIN_SEEDS)
                || stack.is(Items.BEETROOT_SEEDS);
    }

    @Override
    public boolean hurt(DamageSource source, float amount) {
        Entity attacker = source.getEntity();
        if (attacker instanceof Player player) {
            SpriteReputation.hurt(player);
        }
        return super.hurt(source, amount);
    }

    /* ---------------- 服务端 tick：昼夜 / 水 / 生命周期 / 光照 ---------------- */

    @Override
    protected void customServerAiStep() {
        super.customServerAiStep();
        if (!(level() instanceof ServerLevel server)) {
            return;
        }
        long time = server.getGameTime();
        if (time % 5 == 0) {
            updateLight(server);
        }
        if (time % 20 == 0) {
            checkWaterAndDay(server);
        }
        if (time % 100 == 0 && !isRemoved()) {
            tickGrowth();
            if (splitCooldown > 0) {
                splitCooldown -= 100;
            }
            SpriteNest.update(server, this);
        }
    }

    private void tickGrowth() {
        if (!juvenile) {
            return;
        }
        growthTicks -= 100;
        if (growthTicks <= 0) {
            juvenile = false;
            growthTicks = 0;
        }
    }

    /** 未驯服遇水即化；白天无巢日出消散。两者都是死亡方式，不进 Goal 优先级表。 */
    private void checkWaterAndDay(ServerLevel server) {
        SpriteSettings cfg = SpriteSettings.get();
        boolean inWater = server.getFluidState(blockPosition()).is(FluidTags.WATER);
        boolean rain = server.isRaining() && server.canSeeSky(blockPosition());
        if (!tamed && cfg.waterKillsUntamed && (inWater || rain)) {
            dissolve(server);
            return;
        }
        if (isNight(server)) {
            return;
        }
        // 无家可归的日出消散；附近有未满巢的由 SpriteNest.update 收编，不死
        if (!tamed && nestPos == null
                && !SpriteNest.hasVacantNestNear(server, blockPosition())) {
            dissolve(server);
        }
    }

    private void dissolve(ServerLevel server) {
        PollenDustFx.burst(server, blockPosition(), PollenDustFx.Mode.BREAK);
        this.discard();
    }

    public static boolean isNight(Level level) {
        long t = level.getDayTime() % 24000L;
        return t >= 13000L && t < 23000L;
    }

    /** 环境光走虚拟表；水下熄灭只给已驯服的用，且不杀精灵。 */
    private void updateLight(ServerLevel server) {
        if (!LightCompat.lightingEnabled()) {
            removeLight();
            return;
        }
        int base = juvenile ? LIGHT_JUVENILE : LIGHT_ADULT;
        int level = tamed
                ? MinecraftLightBridge.waterSensitiveLevel(server, blockPosition(), base)
                : base;
        String key = MinecraftLightBridge.levelKeyOf(server);
        BlockPos pos = blockPosition();
        long packed = pos.asLong();
        if (level <= 0) {
            removeLight();
            return;
        }
        if (lightKey != null && lightKey.equals(key)
                && lightPacked == packed && lightLevel == level) {
            return; // 静止零开销
        }
        removeLight();
        LightSources.register(key, sourceId(), packed,
                pos.getX(), pos.getY(), pos.getZ(), level);
        lightKey = key;
        lightPacked = packed;
        lightLevel = level;
    }

    private void removeLight() {
        if (lightKey != null) {
            LightSources.remove(lightKey, sourceId());
        }
        lightKey = null;
        lightLevel = -1;
    }

    private long sourceId() {
        return getUUID().getMostSignificantBits() ^ getUUID().getLeastSignificantBits();
    }

    @Override
    public void remove(Entity.RemovalReason reason) {
        removeLight();
        super.remove(reason);
    }

    /* ---------------- Goals ---------------- */

    private abstract static class SpriteGoal extends Goal {
        protected final PollenSprite sprite;

        SpriteGoal(PollenSprite sprite) {
            this.sprite = sprite;
            setFlags(EnumSet.of(Flag.MOVE));
        }
    }

    /** 躲避 > 入住 > 消散 > 盘旋：手持水桶或声誉过低时躲得更远。 */
    private static class AvoidGoal extends SpriteGoal {
        private @Nullable Player target;
        private double radius;

        AvoidGoal(PollenSprite sprite) {
            super(sprite);
        }

        @Override
        public boolean canUse() {
            SpriteSettings cfg = SpriteSettings.get();
            Player chosen = null;
            double best = Double.MAX_VALUE;
            double r = 0;
            for (Player player : sprite.level().players()) {
                boolean bucket = player.getMainHandItem().is(Items.WATER_BUCKET)
                        || player.getOffhandItem().is(Items.WATER_BUCKET);
                boolean low = sprite.level() instanceof ServerLevel server
                        && SpriteReputation.get(server).tooLow(player.getUUID());
                if (!bucket && !low) {
                    continue;
                }
                double avoid = low ? cfg.lowRepAvoidRadius : cfg.avoidRadius;
                double dist = sprite.distanceTo(player);
                if (dist < avoid && dist < best) {
                    chosen = player;
                    best = dist;
                    r = avoid;
                }
            }
            target = chosen;
            radius = r;
            return target != null;
        }

        @Override
        public boolean canContinueToUse() {
            return target != null && !target.isRemoved() && sprite.distanceTo(target) < radius;
        }

        @Override
        public void tick() {
            if (target == null) {
                return;
            }
            Vec3 away = sprite.position().subtract(target.position()).normalize().scale(radius);
            Vec3 to = target.position().add(away);
            sprite.getMoveControl().setWantedPosition(to.x, to.y + 1.0D, to.z, 1.0D);
            sprite.getLookControl().setLookAt(target);
        }

        @Override
        public void stop() {
            target = null;
        }
    }

    /** 夜里范围内有玩家路过，就在其周围盘旋（移动火把）。 */
    private static class CircleGoal extends SpriteGoal {
        private @Nullable Player target;
        private float angle;

        CircleGoal(PollenSprite sprite) {
            super(sprite);
        }

        @Override
        public boolean canUse() {
            if (sprite.isTamed() || !isNight(sprite.level())) {
                return false;
            }
            SpriteSettings cfg = SpriteSettings.get();
            Player nearest = null;
            double best = cfg.nightRadius;
            for (Player player : sprite.level().players()) {
                double dist = sprite.distanceTo(player);
                if (dist < best) {
                    best = dist;
                    nearest = player;
                }
            }
            target = nearest;
            if (target != null) {
                angle = sprite.level().random.nextFloat() * 360.0F;
            }
            return target != null;
        }

        @Override
        public boolean canContinueToUse() {
            return target != null && !target.isRemoved()
                    && sprite.distanceTo(target) < SpriteSettings.get().nightRadius * 1.5D
                    && isNight(sprite.level());
        }

        @Override
        public void tick() {
            if (target == null) {
                return;
            }
            angle += 0.12F;
            double r = SpriteSettings.get().circleRadius;
            double x = target.getX() + Math.cos(angle) * r;
            double z = target.getZ() + Math.sin(angle) * r;
            sprite.getMoveControl().setWantedPosition(x, target.getY() + 1.4D, z, 0.8D);
        }

        @Override
        public void stop() {
            target = null;
        }
    }

    /** 白天有巢归巢；驯服的不归巢。 */
    private static class ReturnGoal extends SpriteGoal {
        ReturnGoal(PollenSprite sprite) {
            super(sprite);
        }

        @Override
        public boolean canUse() {
            return !sprite.isTamed() && !isNight(sprite.level()) && sprite.nestPos() != null
                    && sprite.distanceToSqr(Vec3.atCenterOf(sprite.nestPos())) > 4.0D;
        }

        @Override
        public void tick() {
            BlockPos nest = sprite.nestPos();
            if (nest == null) {
                return;
            }
            sprite.getMoveControl().setWantedPosition(
                    nest.getX() + 0.5D, nest.getY() + 1.0D, nest.getZ() + 0.5D, 0.9D);
        }
    }

    /** 夜里以自己巢坐标为中心的固定范围内游荡；无巢则就地小幅飘。 */
    private static class WanderGoal extends SpriteGoal {
        private Vec3 target = Vec3.ZERO;

        WanderGoal(PollenSprite sprite) {
            super(sprite);
        }

        @Override
        public boolean canUse() {
            if (!isNight(sprite.level()) && !sprite.isTamed()) {
                return false;
            }
            RandomSource random = sprite.getRandom();
            if (random.nextInt(8) != 0) {
                return false;
            }
            double r = SpriteSettings.get().nightRadius * 0.6D;
            Vec3 centre = sprite.nestPos() == null
                    ? sprite.position() : Vec3.atCenterOf(sprite.nestPos());
            double a = random.nextDouble() * Math.PI * 2.0D;
            target = centre.add(Math.cos(a) * r * random.nextDouble(),
                    random.nextDouble() * 2.0D - 0.5D,
                    Math.sin(a) * r * random.nextDouble());
            return true;
        }

        @Override
        public boolean canContinueToUse() {
            return sprite.distanceToSqr(target) > 0.6D;
        }

        @Override
        public void tick() {
            sprite.getMoveControl().setWantedPosition(target.x, target.y, target.z, 0.6D);
        }
    }
}
