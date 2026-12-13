package undergrass.pollen.client;

import net.minecraft.client.model.HierarchicalModel;
import net.minecraft.client.model.geom.ModelLayerLocation;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeDeformation;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.model.geom.builders.MeshDefinition;
import net.minecraft.client.model.geom.builders.PartDefinition;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import undergrass.entity.PollenSprite;

/**
 * 花粉精灵模型：暂时借用悦灵的外形与**动画**，几何 / 贴图 / 动画常量都是
 * 复制而非引用 —— 不引用 minecraft:allay 的模型层、贴图路径，也不再调用
 * AllayModel.createBodyLayer()。
 *
 * 几何：createBodyLayer() 逐字复制 1.21.1 AllayModel#createBodyLayer 的
 * 七个部件与 UV / CubeDeformation / PartPose，烘到自家
 * undergrass:pollen_sprite 层；这样换正式模型时只改这一个方法。
 * 动画：setupAnim 逐字复制 1.21.1 AllayModel#setupAnim 的飞行主路径（头随视线、
 * 翅膀摆动、身体前倾、悬浮起伏、手臂摆动），连浮点常量都保持原值。
 * 悦灵特有的三套状态（跳舞 isDancing、旋转 isSpinning/getSpinningProgress、
 * 持物 getHoldingItemAnimationProgress）我们的精灵没有，退化为 false / 0，
 * 公式结构保留，以后要接只改状态量。
 * 渲染类型也照原版构造：super(RenderType::entityTranslucent)。
 */
public final class PollenSpriteModel extends HierarchicalModel<PollenSprite> {
    public static final ModelLayerLocation LAYER = new ModelLayerLocation(
            ResourceLocation.fromNamespaceAndPath("undergrass", "pollen_sprite"), "main");

    private static final float DEG_TO_RAD = (float) (Math.PI / 180.0);

    // 部件层级严格照原版：root / head / body / body.{right_arm,left_arm,right_wing,left_wing}
    private final ModelPart root;
    private final ModelPart head;
    private final ModelPart body;
    private final ModelPart rightArm;
    private final ModelPart leftArm;
    private final ModelPart rightWing;
    private final ModelPart leftWing;

    public PollenSpriteModel(ModelPart baked) {
        super(RenderType::entityTranslucent);
        this.root = baked.getChild("root");
        this.head = this.root.getChild("head");
        this.body = this.root.getChild("body");
        this.rightArm = this.body.getChild("right_arm");
        this.leftArm = this.body.getChild("left_arm");
        this.rightWing = this.body.getChild("right_wing");
        this.leftWing = this.body.getChild("left_wing");
    }

    /**
     * 1.21.1 AllayModel#createBodyLayer，逐字复制（常量、UV、pose 全原值）：
     * root(23.5) → head(0,0) / body(0,10)+(0,16) → 双臂(23,0)(23,6)、
     * 双翼(16,14)；纹理 32×32。不是手写仿形，也不再运行时调原版方法。
     */
    public static LayerDefinition createBodyLayer() {
        MeshDefinition meshdefinition = new MeshDefinition();
        PartDefinition partdefinition = meshdefinition.getRoot();
        PartDefinition partdefinition1 = partdefinition.addOrReplaceChild("root",
                CubeListBuilder.create(), PartPose.offset(0.0F, 23.5F, 0.0F));
        partdefinition1.addOrReplaceChild("head",
                CubeListBuilder.create().texOffs(0, 0)
                        .addBox(-2.5F, -5.0F, -2.5F, 5.0F, 5.0F, 5.0F, new CubeDeformation(0.0F)),
                PartPose.offset(0.0F, -3.99F, 0.0F));
        PartDefinition partdefinition2 = partdefinition1.addOrReplaceChild("body",
                CubeListBuilder.create()
                        .texOffs(0, 10).addBox(-1.5F, 0.0F, -1.0F, 3.0F, 4.0F, 2.0F, new CubeDeformation(0.0F))
                        .texOffs(0, 16).addBox(-1.5F, 0.0F, -1.0F, 3.0F, 5.0F, 2.0F, new CubeDeformation(-0.2F)),
                PartPose.offset(0.0F, -4.0F, 0.0F));
        partdefinition2.addOrReplaceChild("right_arm",
                CubeListBuilder.create().texOffs(23, 0)
                        .addBox(-0.75F, -0.5F, -1.0F, 1.0F, 4.0F, 2.0F, new CubeDeformation(-0.01F)),
                PartPose.offset(-1.75F, 0.5F, 0.0F));
        partdefinition2.addOrReplaceChild("left_arm",
                CubeListBuilder.create().texOffs(23, 6)
                        .addBox(-0.25F, -0.5F, -1.0F, 1.0F, 4.0F, 2.0F, new CubeDeformation(-0.01F)),
                PartPose.offset(1.75F, 0.5F, 0.0F));
        partdefinition2.addOrReplaceChild("right_wing",
                CubeListBuilder.create().texOffs(16, 14)
                        .addBox(0.0F, 1.0F, 0.0F, 0.0F, 5.0F, 8.0F, new CubeDeformation(0.0F)),
                PartPose.offset(-0.5F, 0.0F, 0.6F));
        partdefinition2.addOrReplaceChild("left_wing",
                CubeListBuilder.create().texOffs(16, 14)
                        .addBox(0.0F, 1.0F, 0.0F, 0.0F, 5.0F, 8.0F, new CubeDeformation(0.0F)),
                PartPose.offset(0.5F, 0.0F, 0.6F));
        return LayerDefinition.create(meshdefinition, 32, 32);
    }

    @Override
    public ModelPart root() {
        return root;
    }

    /**
     * 1.21.1 AllayModel#setupAnim 的飞行主路径，逐字复制：
     * 悬浮 / 翅膀 / 身体 / 手臂 / 头部都按悦灵的节奏动，不是自编动画。
     */
    @Override
    public void setupAnim(PollenSprite entity, float limbSwing, float limbSwingAmount,
                          float ageInTicks, float netHeadYaw, float headPitch) {
        root().getAllParts().forEach(ModelPart::resetPose);

        float f = ageInTicks * 20.0F * DEG_TO_RAD + limbSwing;
        float f1 = Mth.cos(f) * (float) Math.PI * 0.15F + limbSwingAmount;
        float f3 = ageInTicks * 9.0F * DEG_TO_RAD;
        float f4 = Math.min(limbSwingAmount / 0.3F, 1.0F);
        float f5 = 1.0F - f4;
        // 悦灵的 getHoldingItemAnimationProgress：我们不持物，恒 0
        float f6 = 0.0F;
        // 跳舞 / 旋转分支不适用，恒走非跳舞分支
        head.xRot = headPitch * DEG_TO_RAD;
        head.yRot = netHeadYaw * DEG_TO_RAD;

        rightWing.xRot = 0.43633232F * (1.0F - f4);
        rightWing.yRot = (float) (-Math.PI / 4) + f1;
        leftWing.xRot = 0.43633232F * (1.0F - f4);
        leftWing.yRot = (float) (Math.PI / 4) - f1;
        body.xRot = f4 * (float) (Math.PI / 4);
        float f12 = f6 * Mth.lerp(f4, (float) (-Math.PI / 3), -1.134464F);
        root.y = root.y + (float) Math.cos((double) f3) * 0.25F * f5;
        rightArm.xRot = f12;
        leftArm.xRot = f12;
        float f13 = f5 * (1.0F - f6);
        float f14 = 0.43633232F
                - Mth.cos(f3 + (float) (Math.PI * 3.0 / 2.0)) * (float) Math.PI * 0.075F * f13;
        leftArm.zRot = -f14;
        rightArm.zRot = f14;
        rightArm.yRot = 0.27925268F * f6;
        leftArm.yRot = -0.27925268F * f6;
    }
}
