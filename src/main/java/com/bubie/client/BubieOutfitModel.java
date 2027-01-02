package com.bubie.client;

import com.bubie.Bubie;
import com.bubie.entity.BubieEntity;
import com.bubie.entity.Outfit;
import com.bubie.entity.OutfitSet;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.model.HierarchicalModel;
import net.minecraft.client.model.geom.ModelLayerLocation;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.model.geom.builders.MeshDefinition;
import net.minecraft.client.model.geom.builders.PartDefinition;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.util.Mth;

/**
 * The 3D pieces of the outfits (hats, pompom, bell, collar), drawn on top of the animated {@link BubieModel}.
 * Each group is a child of an empty head/torso part whose pose is copied from the parent model every frame, so
 * the pieces follow every animation (walking, sitting, sleeping, waving, dancing) without touching the face screen.
 * Texture layout: the <id>_3d textures, painted by tools/gen_textures.py.
 */
public class BubieOutfitModel extends HierarchicalModel<BubieEntity> {
    public static final ModelLayerLocation LAYER = new ModelLayerLocation(Bubie.id("bubie_outfit"), "main");

    private final ModelPart root, head, torso;
    private final ModelPart santaHat, santaPompom, elfHat, elfBell, elfCollar;
    private final ModelPart maidBand, maidRibbonLeft, maidRibbonRight, maidSkirt, maidBow, maidBowTails;
    private final ModelPart wizardHat, wizardTip, wizardCollar;
    private final ModelPart astroGear, astroAntenna, astroPack;
    private final ModelPart catEars, catEarLeft, catEarRight, catTail;
    private final ModelPart nightcap, nightcapHang, nightcapPompom;
    private final ModelPart sleepMask, robeCollar, robeHem, robeBow, robeBowTails;
    private final ModelPart kiguHood, kiguCrown, enderBlock;
    private final ModelPart beeAntennae, beeWings, beeWingLeft, beeWingRight, beeStinger;
    private final ModelPart axolotlGills, axolotlGillLeft, axolotlGillRight, axolotlTail;
    private final ModelPart frogEyes;
    private final ModelPart labGoggles, labCoat, labFlask;
    private final ModelPart pithHelmet, explorerScarf, explorerScarfTail, explorerPack, explorerLantern;
    private final ModelPart mummyWraps, mummyStrip, mummyCollar, mummyTail;
    private final ModelPart tricorn, parrot, parrotHead, parrotWingLeft, parrotWingRight, pirateSash, pirateSashTail, pirateCoat, cutlass;
    private final ModelPart diverHelmet, diverCollar, diverTanks;
    private final ModelPart ninjaHood, ninjaTailShort, ninjaTailLong, ninjaScarf, shuriken;
    private final ModelPart wardenHorns, wardenHornLeft, wardenHornRight, wardenRibs, wardenSoul;

    public BubieOutfitModel(ModelPart root) {
        this.root = root;
        head = root.getChild("head");
        torso = root.getChild("torso");
        santaHat = head.getChild("santa_hat");
        santaPompom = santaHat.getChild("tip").getChild("pompom");
        elfHat = head.getChild("elf_hat");
        elfBell = elfHat.getChild("tip").getChild("bell");
        elfCollar = torso.getChild("elf_collar");
        maidBand = head.getChild("maid_band");
        maidRibbonLeft = maidBand.getChild("ribbon_left");
        maidRibbonRight = maidBand.getChild("ribbon_right");
        maidSkirt = torso.getChild("maid_skirt");
        maidBow = torso.getChild("maid_bow");
        maidBowTails = maidBow.getChild("bow_tails");
        wizardHat = head.getChild("wizard_hat");
        wizardTip = wizardHat.getChild("cone_tip");
        wizardCollar = torso.getChild("wizard_collar");
        astroGear = head.getChild("astro_gear");
        astroAntenna = astroGear.getChild("antenna");
        astroPack = torso.getChild("astro_pack");
        catEars = head.getChild("cat_ears");
        catEarLeft = catEars.getChild("ear_left");
        catEarRight = catEars.getChild("ear_right");
        catTail = torso.getChild("cat_tail");
        nightcap = head.getChild("nightcap");
        nightcapHang = nightcap.getChild("hang");
        nightcapPompom = nightcapHang.getChild("pompom");
        sleepMask = head.getChild("sleep_mask");
        robeCollar = torso.getChild("robe_collar");
        robeHem = torso.getChild("robe_hem");
        robeBow = torso.getChild("robe_bow");
        robeBowTails = robeBow.getChild("tails");
        kiguHood = head.getChild("kigu_hood");
        kiguCrown = kiguHood.getChild("crown");
        enderBlock = torso.getChild("ender_block");
        beeAntennae = kiguHood.getChild("bee_antennae");
        beeWings = torso.getChild("bee_wings");
        beeWingLeft = beeWings.getChild("left");
        beeWingRight = beeWings.getChild("right");
        beeStinger = torso.getChild("bee_stinger");
        axolotlGills = kiguHood.getChild("axolotl_gills");
        axolotlGillLeft = axolotlGills.getChild("left");
        axolotlGillRight = axolotlGills.getChild("right");
        axolotlTail = torso.getChild("axolotl_tail");
        frogEyes = kiguHood.getChild("frog_eyes");
        labGoggles = head.getChild("lab_goggles");
        labCoat = torso.getChild("lab_coat");
        labFlask = torso.getChild("lab_flask");
        pithHelmet = head.getChild("pith_helmet");
        explorerScarf = torso.getChild("explorer_scarf");
        explorerScarfTail = explorerScarf.getChild("tail");
        explorerPack = torso.getChild("explorer_pack");
        explorerLantern = explorerPack.getChild("lantern");
        mummyWraps = head.getChild("mummy_wraps");
        mummyStrip = mummyWraps.getChild("strip");
        mummyCollar = torso.getChild("mummy_collar");
        mummyTail = torso.getChild("mummy_tail");
        tricorn = head.getChild("tricorn");
        parrot = tricorn.getChild("parrot");
        parrotHead = parrot.getChild("head");
        parrotWingLeft = parrot.getChild("wing_left");
        parrotWingRight = parrot.getChild("wing_right");
        pirateSash = torso.getChild("pirate_sash");
        pirateSashTail = pirateSash.getChild("tail");
        pirateCoat = torso.getChild("pirate_coat");
        cutlass = torso.getChild("cutlass");
        diverHelmet = head.getChild("diver_helmet");
        diverCollar = torso.getChild("diver_collar");
        diverTanks = torso.getChild("diver_tanks");
        ninjaHood = head.getChild("ninja_hood");
        ninjaTailShort = ninjaHood.getChild("tail_short");
        ninjaTailLong = ninjaHood.getChild("tail_long");
        ninjaScarf = torso.getChild("ninja_scarf");
        shuriken = torso.getChild("shuriken");
        wardenHorns = kiguHood.getChild("warden_horns");
        wardenHornLeft = wardenHorns.getChild("left");
        wardenHornRight = wardenHorns.getChild("right");
        wardenRibs = torso.getChild("warden_ribs");
        wardenSoul = wardenRibs.getChild("soul");
    }

    public static LayerDefinition createLayer() {
        MeshDefinition mesh = new MeshDefinition();
        PartDefinition parts = mesh.getRoot();
        PartDefinition head = parts.addOrReplaceChild("head", CubeListBuilder.create(), PartPose.offset(0.0F, 16.0F, 0.0F));
        PartDefinition torso = parts.addOrReplaceChild("torso", CubeListBuilder.create(), PartPose.offset(0.0F, 21.0F, 0.0F));

        // Santa: a white fur band around the monitor, a red hat in steps leaning right, a pompom on the tip.
        PartDefinition santa = head.addOrReplaceChild("santa_hat", CubeListBuilder.create(), PartPose.ZERO);
        santa.addOrReplaceChild("brim",
                CubeListBuilder.create().texOffs(0, 0).addBox(-6.5F, -9.5F, -4.5F, 13, 2, 9), PartPose.ZERO);
        santa.addOrReplaceChild("base",
                CubeListBuilder.create().texOffs(0, 12).addBox(-4.5F, -11.5F, -3.5F, 9, 2, 7), PartPose.ZERO);
        santa.addOrReplaceChild("middle",
                CubeListBuilder.create().texOffs(0, 22).addBox(-3.0F, -2.0F, -2.5F, 6, 2, 5),
                PartPose.offsetAndRotation(0.0F, -11.5F, 0.0F, 0.0F, 0.0F, 0.18F));
        PartDefinition santaTip = santa.addOrReplaceChild("tip",
                CubeListBuilder.create().texOffs(0, 30).addBox(-2.0F, -2.0F, -2.0F, 4, 2, 4),
                PartPose.offsetAndRotation(1.0F, -13.0F, 0.0F, 0.0F, 0.0F, 0.55F));
        santaTip.addOrReplaceChild("pompom",
                CubeListBuilder.create().texOffs(0, 37).addBox(-1.5F, -1.5F, -1.5F, 3, 3, 3),
                PartPose.offset(3.0F, -2.0F, 0.0F));

        // Elf: a red jagged band, a tall green hat leaning back, and a golden bell.
        PartDefinition elf = head.addOrReplaceChild("elf_hat", CubeListBuilder.create(), PartPose.ZERO);
        elf.addOrReplaceChild("brim",
                CubeListBuilder.create().texOffs(0, 0).addBox(-6.5F, -9.5F, -4.5F, 13, 2, 9), PartPose.ZERO);
        elf.addOrReplaceChild("base",
                CubeListBuilder.create().texOffs(0, 12).addBox(-4.5F, -11.5F, -3.5F, 9, 2, 7), PartPose.ZERO);
        elf.addOrReplaceChild("middle",
                CubeListBuilder.create().texOffs(0, 22).addBox(-3.0F, -3.0F, -2.5F, 6, 3, 5),
                PartPose.offsetAndRotation(0.0F, -11.5F, 0.0F, 0.0F, 0.0F, -0.12F));
        PartDefinition elfTip = elf.addOrReplaceChild("tip",
                CubeListBuilder.create().texOffs(0, 31).addBox(-1.5F, -3.0F, -1.5F, 3, 3, 3),
                PartPose.offsetAndRotation(0.0F, -14.5F, -0.5F, -0.12F, 0.0F, -0.30F));
        elfTip.addOrReplaceChild("bell",
                CubeListBuilder.create().texOffs(0, 38).addBox(-1.0F, -1.0F, -1.0F, 2, 2, 2),
                PartPose.offset(0.0F, -3.0F, 0.0F));

        // Maid: a slim lace headband over the monitor, a tiered central frill crest, and hanging side ribbons.
        PartDefinition maid = head.addOrReplaceChild("maid_band", CubeListBuilder.create(), PartPose.ZERO);
        maid.addOrReplaceChild("band",
                CubeListBuilder.create().texOffs(0, 0).addBox(-6.5F, -8.8F, -2.0F, 13, 1, 3), PartPose.ZERO);
        maid.addOrReplaceChild("frill_center",
                CubeListBuilder.create().texOffs(0, 6).addBox(-4.5F, -10.8F, -1.0F, 9, 2, 1), PartPose.ZERO);
        maid.addOrReplaceChild("frill_top",
                CubeListBuilder.create().texOffs(22, 6).addBox(-2.5F, -11.8F, -1.0F, 5, 1, 1), PartPose.ZERO);
        maid.addOrReplaceChild("ribbon_left",
                CubeListBuilder.create().texOffs(0, 12).addBox(-1.0F, 0.0F, -1.0F, 1, 3, 2),
                PartPose.offset(-6.0F, -8.3F, -0.5F));
        maid.addOrReplaceChild("ribbon_right",
                CubeListBuilder.create().texOffs(8, 12).addBox(0.0F, 0.0F, -1.0F, 1, 3, 2),
                PartPose.offset(6.0F, -8.3F, -0.5F));

        // The elf's collar sits on the top of the torso, a thin lip slightly wider than the body.
        torso.addOrReplaceChild("elf_collar",
                CubeListBuilder.create().texOffs(0, 44).addBox(-3.5F, -4.5F, -2.5F, 7, 1, 5), PartPose.ZERO);
        // Maid body 3D pieces: pleated lace hem around the lower dress and a 3D apron bow on the back.
        torso.addOrReplaceChild("maid_skirt",
                CubeListBuilder.create().texOffs(0, 20).addBox(-3.5F, -1.0F, -2.5F, 7, 1, 5), PartPose.ZERO);
        PartDefinition bow = torso.addOrReplaceChild("maid_bow",
                CubeListBuilder.create().texOffs(0, 28).addBox(-2.0F, -3.5F, 2.0F, 4, 2, 1), PartPose.ZERO);
        bow.addOrReplaceChild("bow_tails",
                CubeListBuilder.create().texOffs(12, 28).addBox(-1.0F, 0.0F, -0.5F, 2, 2, 1),
                PartPose.offset(0.0F, -1.6F, 2.5F));

        // Wizard: wide starry brim, pointed midnight-blue hat leaning to the side, and a starry collar.
        PartDefinition wizard = head.addOrReplaceChild("wizard_hat", CubeListBuilder.create(), PartPose.ZERO);
        wizard.addOrReplaceChild("brim",
                CubeListBuilder.create().texOffs(0, 0).addBox(-8.0F, -9.0F, -6.0F, 16, 1, 12), PartPose.ZERO);
        wizard.addOrReplaceChild("cone_base",
                CubeListBuilder.create().texOffs(0, 14).addBox(-5.0F, -12.0F, -4.0F, 10, 3, 8), PartPose.ZERO);
        wizard.addOrReplaceChild("cone_mid",
                CubeListBuilder.create().texOffs(0, 26).addBox(-3.0F, -3.0F, -2.5F, 6, 3, 5),
                PartPose.offsetAndRotation(0.0F, -12.0F, 0.0F, 0.0F, 0.0F, -0.14F));
        wizard.addOrReplaceChild("cone_tip",
                CubeListBuilder.create().texOffs(24, 26).addBox(-1.5F, -3.0F, -1.5F, 3, 3, 3),
                PartPose.offsetAndRotation(-0.4F, -14.8F, 0.0F, 0.0F, 0.0F, -0.36F));
        torso.addOrReplaceChild("wizard_collar",
                CubeListBuilder.create().texOffs(0, 36).addBox(-3.5F, -4.8F, -2.5F, 7, 1, 5), PartPose.ZERO);

        // Astro: mission helmet rim, bobbing comms antenna, and chunky back oxygen jetpack.
        PartDefinition astro = head.addOrReplaceChild("astro_gear", CubeListBuilder.create(), PartPose.ZERO);
        astro.addOrReplaceChild("band",
                CubeListBuilder.create().texOffs(0, 0).addBox(-6.5F, -9.0F, -4.5F, 13, 1, 9), PartPose.ZERO);
        PartDefinition antenna = astro.addOrReplaceChild("antenna",
                CubeListBuilder.create().texOffs(0, 12).addBox(-0.5F, -3.5F, -0.5F, 1, 4, 1),
                PartPose.offset(4.5F, -9.0F, 0.0F));
        antenna.addOrReplaceChild("tip",
                CubeListBuilder.create().texOffs(6, 12).addBox(-1.0F, -4.5F, -1.0F, 2, 1, 2), PartPose.ZERO);
        torso.addOrReplaceChild("astro_pack",
                CubeListBuilder.create().texOffs(0, 20).addBox(-2.5F, -4.5F, 2.0F, 5, 4, 2), PartPose.ZERO);

        // Cat: twitchy 3D cat ears on the CRT and a curled tail on the back that wags as it walks.
        PartDefinition cat = head.addOrReplaceChild("cat_ears", CubeListBuilder.create(), PartPose.ZERO);
        cat.addOrReplaceChild("ear_left",
                CubeListBuilder.create().texOffs(0, 0).addBox(-1.5F, -3.0F, -1.0F, 3, 3, 2),
                PartPose.offset(-4.0F, -8.0F, -1.0F));
        cat.addOrReplaceChild("ear_right",
                CubeListBuilder.create().texOffs(12, 0).addBox(-1.5F, -3.0F, -1.0F, 3, 3, 2),
                PartPose.offset(4.0F, -8.0F, -1.0F));
        PartDefinition tail = torso.addOrReplaceChild("cat_tail",
                CubeListBuilder.create().texOffs(0, 8).addBox(-0.5F, -0.5F, 0.0F, 1, 1, 4),
                PartPose.offsetAndRotation(0.0F, -1.2F, 2.0F, 0.35F, 0.0F, 0.0F));
        tail.addOrReplaceChild("tail_tip",
                CubeListBuilder.create().texOffs(12, 8).addBox(-0.5F, -2.0F, 3.0F, 1, 2, 1), PartPose.ZERO);

        pajamas(head, torso);
        kigurumi(head, torso);
        scientist(head, torso);
        explorer(head, torso);
        mummy(head, torso);
        pirate(head, torso);
        diver(head, torso);
        ninja(head, torso);
        warden(head.getChild("kigu_hood"), torso);
        return LayerDefinition.create(mesh, 64, 64);
    }

    private static PartDefinition group(PartDefinition parent, String name) {
        return group(parent, name, PartPose.ZERO);
    }

    private static PartDefinition group(PartDefinition parent, String name, PartPose pose) {
        return parent.addOrReplaceChild(name, CubeListBuilder.create(), pose);
    }

    private static PartDefinition box(PartDefinition parent, String name, int u, int v, float x, float y, float z,
                                      int w, int h, int d) {
        return box(parent, name, u, v, x, y, z, w, h, d, PartPose.ZERO);
    }

    private static PartDefinition box(PartDefinition parent, String name, int u, int v, float x, float y, float z,
                                      int w, int h, int d, PartPose pose) {
        return parent.addOrReplaceChild(name, CubeListBuilder.create().texOffs(u, v).addBox(x, y, z, w, h, d), pose);
    }

    private static void pajamas(PartDefinition head, PartDefinition torso) {
        // Nightcap: a soft band, then the cap folds over the left side and ends in a pompom beside the monitor.
        PartDefinition cap = group(head, "nightcap");
        box(cap, "band", 0, 0, -6.5F, -9.5F, -4.5F, 13, 2, 9);
        box(cap, "base", 0, 12, -4.5F, -11.5F, -3.5F, 9, 2, 7);
        box(cap, "middle", 0, 22, -2.0F, -13.5F, -2.5F, 7, 2, 5);
        box(cap, "bend", 0, 30, 0.0F, -1.0F, -1.5F, 5, 3, 3, PartPose.offsetAndRotation(4.0F, -12.5F, 0.0F, 0.0F, 0.0F, 0.35F));
        PartDefinition hang = box(cap, "hang", 20, 30, -1.0F, 0.0F, -1.0F, 2, 4, 2, PartPose.offset(8.2F, -11.0F, 0.0F));
        box(hang, "pompom", 32, 30, -1.5F, 0.0F, -1.5F, 3, 3, 3, PartPose.offset(0.0F, 3.5F, 0.0F));

        // Bathrobe: a sleep mask pushed up over the screen, a plush collar and hem, and the belt tied in front.
        PartDefinition mask = group(head, "sleep_mask");
        box(mask, "band", 0, 0, -6.5F, -8.1F, -4.5F, 13, 1, 9);
        box(mask, "pad", 0, 12, -5.0F, -9.6F, -5.5F, 10, 2, 1);
        box(torso, "robe_collar", 0, 20, -3.5F, -4.8F, -2.5F, 7, 1, 5);
        box(torso, "robe_hem", 0, 28, -3.5F, -1.0F, -2.5F, 7, 1, 5);
        PartDefinition bow = box(torso, "robe_bow", 0, 36, -2.0F, -3.0F, -2.8F, 4, 1, 1);
        box(bow, "tails", 12, 36, -1.0F, 0.0F, -0.5F, 2, 2, 1, PartPose.offset(0.0F, -2.1F, -2.4F));
    }

    /**
     * One hood for every mob: it wraps the CRT and the tube behind it, open in front of the screen, and its crown
     * carries the mob's face. Each mob paints it in its own texture and adds its own pieces.
     */
    private static void kigurumi(PartDefinition head, PartDefinition torso) {
        PartDefinition hood = group(head, "kigu_hood");
        box(hood, "brim", 0, 0, -6.5F, -9.5F, -4.5F, 13, 2, 9);
        box(hood, "side_right", 0, 11, -6.5F, -7.5F, -4.5F, 1, 8, 9);
        box(hood, "side_left", 20, 11, 5.5F, -7.5F, -4.5F, 1, 8, 9);
        box(hood, "back", 40, 11, -5.5F, -7.5F, 3.5F, 11, 8, 1);
        box(hood, "tube", 40, 20, -4.5F, -7.5F, 4.5F, 9, 7, 3);
        box(hood, "crown", 0, 30, -5.5F, -12.5F, -4.0F, 11, 3, 8);

        // Enderman: it took a grass block, of course.
        box(torso, "ender_block", 0, 42, -1.5F, -4.2F, 2.0F, 3, 3, 3);

        // Bee: bent antennae, buzzing wings and a stinger.
        PartDefinition antennae = group(hood, "bee_antennae");
        for (int side = -1; side <= 1; side += 2) {
            PartDefinition antenna = box(antennae, side < 0 ? "right" : "left", 0, 42, -0.5F, -3.0F, -0.5F, 1, 3, 1,
                    PartPose.offsetAndRotation(side * 2.5F, -12.3F, -3.0F, 0.35F, 0.0F, side * 0.15F));
            box(antenna, "tip", 6, 42, -0.5F, -3.0F, -1.5F, 1, 1, 1);
        }
        PartDefinition wings = group(torso, "bee_wings");
        box(wings, "left", 12, 42, 0.0F, -2.0F, 0.0F, 6, 4, 1, PartPose.offsetAndRotation(0.5F, -3.0F, 2.2F, 0.0F, -0.45F, 0.0F));
        box(wings, "right", 12, 48, -6.0F, -2.0F, 0.0F, 6, 4, 1, PartPose.offsetAndRotation(-0.5F, -3.0F, 2.2F, 0.0F, 0.45F, 0.0F));
        box(torso, "bee_stinger", 0, 48, -0.5F, -1.5F, 2.0F, 1, 1, 2);

        // Axolotl: feathery gills swept back from the cheeks and a paddle tail.
        PartDefinition gills = group(hood, "axolotl_gills");
        box(gills, "left", 0, 42, 0.0F, -4.0F, 0.0F, 4, 7, 1, PartPose.offsetAndRotation(6.0F, -6.0F, -1.0F, 0.0F, -0.4F, 0.0F));
        box(gills, "right", 12, 42, -4.0F, -4.0F, 0.0F, 4, 7, 1, PartPose.offsetAndRotation(-6.0F, -6.0F, -1.0F, 0.0F, 0.4F, 0.0F));
        box(torso, "axolotl_tail", 24, 42, -0.5F, -1.5F, 0.0F, 1, 3, 5, PartPose.offsetAndRotation(0.0F, -2.0F, 1.8F, -0.15F, 0.0F, 0.0F));

        // Frog: no crown, just two big eyes popping out of the top of the hood.
        PartDefinition eyes = group(hood, "frog_eyes");
        box(eyes, "right", 0, 42, -6.0F, -12.5F, -4.0F, 4, 3, 4);
        box(eyes, "left", 16, 42, 2.0F, -12.5F, -4.0F, 4, 3, 4);
    }

    private static void scientist(PartDefinition head, PartDefinition torso) {
        // Safety goggles resting above the screen.
        PartDefinition goggles = group(head, "lab_goggles");
        box(goggles, "strap", 0, 0, -6.5F, -8.1F, -4.5F, 13, 1, 9);
        box(goggles, "lens_right", 0, 12, -5.5F, -10.5F, -5.5F, 5, 3, 1);
        box(goggles, "lens_left", 14, 12, 0.5F, -10.5F, -5.5F, 5, 3, 1);
        box(goggles, "bridge", 28, 12, -0.5F, -9.5F, -5.2F, 1, 1, 1);
        // The coat: a collar, pens in the pocket and long tails, open in front.
        PartDefinition coat = group(torso, "lab_coat");
        box(coat, "collar", 0, 28, -3.5F, -4.8F, -2.5F, 7, 1, 5);
        box(coat, "tails", 0, 20, -3.5F, -1.0F, -2.5F, 7, 2, 5);
        box(coat, "pens", 16, 36, 1.0F, -3.5F, -2.6F, 1, 1, 1);
        // A flask of something green on its back.
        PartDefinition flask = group(torso, "lab_flask");
        box(flask, "body", 0, 36, -1.5F, -3.0F, 2.0F, 3, 2, 2);
        box(flask, "neck", 10, 36, -0.5F, -4.0F, 2.5F, 1, 1, 1);
    }

    private static void explorer(PartDefinition head, PartDefinition torso) {
        PartDefinition helmet = group(head, "pith_helmet");
        box(helmet, "brim", 0, 0, -8.0F, -8.8F, -6.5F, 16, 1, 12);
        box(helmet, "dome", 0, 13, -5.5F, -11.8F, -4.5F, 11, 3, 9);
        box(helmet, "top", 0, 25, -3.5F, -12.8F, -3.0F, 7, 1, 6);
        box(helmet, "button", 40, 13, -0.5F, -13.5F, -0.5F, 1, 1, 1);
        PartDefinition scarf = box(torso, "explorer_scarf", 0, 42, -3.5F, -4.8F, -2.5F, 7, 1, 5);
        box(scarf, "tail", 26, 42, -0.5F, 0.0F, -0.5F, 1, 2, 1, PartPose.offset(1.5F, -3.9F, -2.3F));
        // the backpack: a front pocket, the bedroll strapped under it and a lantern hanging from its side
        PartDefinition pack = box(torso, "explorer_pack", 0, 32, -2.5F, -4.6F, 2.0F, 5, 3, 2);
        box(pack, "pocket", 16, 32, -1.5F, -3.6F, 3.5F, 3, 2, 1);
        box(pack, "bedroll", 0, 38, -3.5F, -1.6F, 2.0F, 7, 2, 2);
        box(pack, "lantern", 26, 32, -1.0F, 0.0F, -1.0F, 2, 3, 2, PartPose.offset(3.8F, -4.6F, 3.1F));
    }

    private static void mummy(PartDefinition head, PartDefinition torso) {
        // one wrapping around the whole monitor, cut out at the screen and wherever a bandage came loose
        PartDefinition wraps = box(head, "mummy_wraps", 0, 0, -6.5F, -8.5F, -4.5F, 13, 9, 9);
        box(wraps, "tube", 0, 18, -4.5F, -7.5F, 4.5F, 9, 7, 3);
        box(wraps, "scarab", 44, 0, -1.5F, -9.6F, -5.3F, 3, 2, 1);
        box(wraps, "strip", 24, 18, 0.0F, 0.0F, -1.0F, 1, 5, 2, PartPose.offset(6.3F, -3.0F, 1.5F));
        box(torso, "mummy_collar", 0, 28, -3.5F, -4.8F, -2.5F, 7, 1, 5);
        box(torso, "mummy_tail", 32, 18, -1.0F, 0.0F, 0.0F, 2, 5, 1, PartPose.offset(-1.0F, -2.5F, 2.0F));
    }

    private static void pirate(PartDefinition head, PartDefinition torso) {
        PartDefinition hat = group(head, "tricorn");
        box(hat, "brim", 0, 0, -7.5F, -8.8F, -5.5F, 15, 1, 11);
        box(hat, "crown", 0, 28, -4.5F, -11.8F, -3.5F, 9, 3, 7);
        box(hat, "flap_front", 0, 12, -6.5F, -3.0F, -1.0F, 13, 3, 1, PartPose.offsetAndRotation(0.0F, -8.6F, -4.5F, 0.15F, 0.0F, 0.0F));
        box(hat, "flap_back", 28, 12, -6.5F, -2.0F, 0.0F, 13, 2, 1, PartPose.offsetAndRotation(0.0F, -8.6F, 4.5F, -0.15F, 0.0F, 0.0F));
        box(hat, "flap_right", 0, 16, -1.0F, -3.0F, -4.5F, 1, 3, 9, PartPose.offsetAndRotation(-6.5F, -8.6F, 0.0F, 0.0F, 0.0F, -0.15F));
        box(hat, "flap_left", 20, 16, 0.0F, -3.0F, -4.5F, 1, 3, 9, PartPose.offsetAndRotation(6.5F, -8.6F, 0.0F, 0.0F, 0.0F, 0.15F));
        // the parrot, on lookout on top of the hat
        PartDefinition bird = box(hat, "parrot", 32, 28, -1.5F, -3.0F, -1.0F, 3, 3, 3, PartPose.offset(1.5F, -11.8F, 0.0F));
        PartDefinition birdHead = box(bird, "head", 44, 28, -1.0F, -2.0F, -1.5F, 2, 2, 2, PartPose.offset(0.0F, -3.0F, 0.0F));
        box(birdHead, "beak", 52, 28, -0.5F, -1.2F, -2.3F, 1, 1, 1);
        box(bird, "wing_left", 32, 34, 0.0F, 0.0F, -1.0F, 1, 2, 3, PartPose.offset(1.4F, -2.8F, 0.0F));
        box(bird, "wing_right", 40, 34, -1.0F, 0.0F, -1.0F, 1, 2, 3, PartPose.offset(-1.4F, -2.8F, 0.0F));
        box(bird, "tail", 48, 34, -0.5F, -1.0F, 2.0F, 1, 1, 3, PartPose.rotation(0.2F, 0.0F, 0.0F));
        PartDefinition sash = box(torso, "pirate_sash", 0, 39, -3.5F, -2.2F, -2.5F, 7, 1, 5);
        box(sash, "tail", 24, 39, -0.5F, 0.0F, -0.5F, 1, 2, 1, PartPose.offset(2.3F, -1.3F, -2.3F));
        box(torso, "pirate_coat", 0, 46, -3.5F, -1.2F, -2.4F, 7, 2, 5);
        PartDefinition sword = group(torso, "cutlass", PartPose.offsetAndRotation(0.0F, -2.3F, 2.7F, 0.0F, 0.0F, 0.75F));
        box(sword, "blade", 30, 39, -0.5F, -1.0F, -0.5F, 1, 5, 1);
        box(sword, "guard", 36, 39, -1.5F, -2.0F, -0.5F, 3, 1, 1);
        box(sword, "hilt", 46, 39, -0.5F, -4.0F, -0.5F, 1, 2, 1);
    }

    private static void diver(PartDefinition head, PartDefinition torso) {
        // a brass helmet around the monitor: the screen is its window
        PartDefinition helmet = box(head, "diver_helmet", 0, 0, -6.5F, -8.5F, -4.5F, 13, 9, 9);
        box(helmet, "dome", 0, 18, -4.5F, -10.2F, -3.5F, 9, 2, 7);
        box(helmet, "valve", 32, 18, -1.5F, -11.2F, -1.5F, 3, 1, 3);
        box(helmet, "port_right", 0, 27, -7.3F, -6.0F, -1.5F, 1, 4, 4);
        box(helmet, "port_left", 10, 27, 6.3F, -6.0F, -1.5F, 1, 4, 4);
        box(helmet, "tube", 20, 27, -4.5F, -7.5F, 4.5F, 9, 7, 3);
        box(torso, "diver_collar", 0, 37, -3.5F, -4.8F, -2.5F, 7, 1, 5);
        PartDefinition tanks = group(torso, "diver_tanks");
        box(tanks, "left", 24, 37, 0.1F, -4.4F, 2.0F, 2, 4, 2);
        box(tanks, "right", 32, 37, -2.1F, -4.4F, 2.0F, 2, 4, 2);
    }

    private static void ninja(PartDefinition head, PartDefinition torso) {
        PartDefinition hood = box(head, "ninja_hood", 0, 0, -6.5F, -8.5F, -4.5F, 13, 9, 9);
        box(hood, "band", 0, 18, -7.0F, -8.4F, -5.0F, 14, 1, 10);
        box(hood, "plate", 48, 18, -2.0F, -8.9F, -5.6F, 4, 2, 1);
        box(hood, "tube", 18, 29, -4.5F, -7.5F, 4.5F, 9, 7, 3);
        box(hood, "knot", 12, 29, 6.6F, -8.9F, 1.5F, 1, 2, 2);
        box(hood, "tail_short", 0, 29, 0.0F, 0.0F, 0.0F, 1, 1, 4, PartPose.offsetAndRotation(7.0F, -8.2F, 3.0F, -0.5F, 0.25F, 0.0F));
        box(hood, "tail_long", 0, 34, 0.0F, 0.0F, 0.0F, 1, 1, 6, PartPose.offsetAndRotation(7.0F, -8.0F, 3.0F, -0.15F, 0.45F, 0.0F));
        box(torso, "ninja_scarf", 0, 42, -3.5F, -4.8F, -2.5F, 7, 1, 5);
        box(torso, "shuriken", 24, 42, -2.5F, -2.5F, 0.0F, 5, 5, 1, PartPose.offset(0.0F, -2.2F, 2.2F));
    }

    /** The warden wears the mobs' hood, with horns that beat like a heart and a soul glowing between its ribs. */
    private static void warden(PartDefinition hood, PartDefinition torso) {
        PartDefinition horns = group(hood, "warden_horns");
        PartDefinition left = box(horns, "left", 10, 42, 0.0F, -3.0F, -0.5F, 4, 4, 1, PartPose.offsetAndRotation(5.3F, -10.5F, -0.5F, 0.0F, 0.0F, -0.2F));
        box(left, "tip", 28, 42, 2.0F, -6.0F, -0.5F, 3, 3, 1);
        PartDefinition right = box(horns, "right", 0, 42, -4.0F, -3.0F, -0.5F, 4, 4, 1, PartPose.offsetAndRotation(-5.3F, -10.5F, -0.5F, 0.0F, 0.0F, 0.2F));
        box(right, "tip", 20, 42, -5.0F, -6.0F, -0.5F, 3, 3, 1);
        PartDefinition ribs = box(torso, "warden_ribs", 36, 42, -2.5F, -4.3F, -2.7F, 5, 3, 1);
        box(ribs, "soul", 48, 42, -1.0F, -3.8F, -2.8F, 2, 2, 1);
    }

    @Override
    public ModelPart root() {
        return root;
    }

    @Override
    public void setupAnim(BubieEntity bubie, float limbSwing, float limbSwingAmount, float ageInTicks, float netHeadYaw, float headPitch) {
        setup(bubie, limbSwingAmount, ageInTicks, false);
    }



    /**
     * Resets the pieces, shows the group of the worn outfit and gives the pompom/bell a gentle swing. With
     * {@code bareHead} the outfit's head pieces stay hidden, so a job hat can sit there instead; its body pieces stay.
     */
    public void setup(BubieEntity bubie, float limbSwingAmount, float ageInTicks, boolean bareHead) {
        setup(bubie.getLook().outfitType(), bubie.getId(), limbSwingAmount, ageInTicks, bareHead);
    }

    /** The same without an entity, for the Bubie on a player's back; {@code id} only keeps two of them out of step. */
    void setup(Outfit outfit, int id, float limbSwingAmount, float ageInTicks, boolean bareHead) {
        root.getAllParts().forEach(part -> {
            part.resetPose();
            part.skipDraw = false;
        });
        santaHat.visible = outfit == Outfit.SANTA && !bareHead;
        elfHat.visible = outfit == Outfit.ELF && !bareHead;
        elfCollar.visible = outfit == Outfit.ELF;
        maidBand.visible = outfit == Outfit.MAID && !bareHead;
        maidSkirt.visible = outfit == Outfit.MAID;
        maidBow.visible = outfit == Outfit.MAID;
        wizardHat.visible = outfit == Outfit.WIZARD && !bareHead;
        wizardCollar.visible = outfit == Outfit.WIZARD;
        astroGear.visible = outfit == Outfit.ASTRO && !bareHead;
        astroPack.visible = outfit == Outfit.ASTRO;
        catEars.visible = outfit == Outfit.CAT && !bareHead;
        catTail.visible = outfit == Outfit.CAT;
        nightcap.visible = outfit == Outfit.PAJAMA && !bareHead;
        sleepMask.visible = outfit == Outfit.ROBE && !bareHead;
        robeCollar.visible = robeHem.visible = robeBow.visible = outfit == Outfit.ROBE;
        kiguHood.visible = (outfit.set() == OutfitSet.KIGURUMI || outfit == Outfit.WARDEN) && !bareHead;
        kiguCrown.visible = outfit != Outfit.FROG;
        enderBlock.visible = outfit == Outfit.ENDERMAN;
        beeAntennae.visible = beeWings.visible = beeStinger.visible = outfit == Outfit.BEE;
        axolotlGills.visible = axolotlTail.visible = outfit == Outfit.AXOLOTL;
        frogEyes.visible = outfit == Outfit.FROG;
        labGoggles.visible = outfit == Outfit.SCIENTIST && !bareHead;
        labCoat.visible = labFlask.visible = outfit == Outfit.SCIENTIST;
        pithHelmet.visible = outfit == Outfit.EXPLORER && !bareHead;
        explorerScarf.visible = explorerPack.visible = outfit == Outfit.EXPLORER;
        mummyWraps.visible = outfit == Outfit.MUMMY && !bareHead;
        mummyCollar.visible = mummyTail.visible = outfit == Outfit.MUMMY;
        tricorn.visible = outfit == Outfit.PIRATE && !bareHead;
        pirateSash.visible = pirateCoat.visible = cutlass.visible = outfit == Outfit.PIRATE;
        diverHelmet.visible = outfit == Outfit.DIVER && !bareHead;
        diverCollar.visible = diverTanks.visible = outfit == Outfit.DIVER;
        ninjaHood.visible = outfit == Outfit.NINJA && !bareHead;
        ninjaScarf.visible = shuriken.visible = outfit == Outfit.NINJA;
        wardenHorns.visible = wardenRibs.visible = outfit == Outfit.WARDEN;
        float walk = Math.min(1.0F, limbSwingAmount * 1.4F);
        float sway = Mth.sin(ageInTicks * 0.12F) * 0.07F + Mth.cos(ageInTicks * 0.40F) * 0.05F * walk;
        if (outfit == Outfit.SANTA) {
            santaPompom.zRot = sway * 1.4F;
            santaPompom.xRot = sway * 0.8F;
        } else if (outfit == Outfit.ELF) {
            elfBell.zRot = -sway;
            elfBell.xRot = sway * 0.6F;
        } else if (outfit == Outfit.MAID) {
            maidRibbonLeft.zRot = 0.08F + sway * 1.2F;
            maidRibbonRight.zRot = -0.08F - sway * 1.2F;
            maidBowTails.xRot = 0.12F + Math.abs(sway) * 1.6F;
        } else if (outfit == Outfit.WIZARD) {
            wizardTip.zRot = -0.36F + sway * 1.1F;
        } else if (outfit == Outfit.ASTRO) {
            astroAntenna.zRot = sway * 1.5F;
            astroAntenna.xRot = sway * 0.9F;
        } else if (outfit == Outfit.CAT) {
            catTail.yRot = Mth.sin(ageInTicks * (0.16F + walk * 0.25F)) * (0.28F + walk * 0.22F);
            // cute occasional ear twitch
            float earCycle = (ageInTicks + id * 17.0F) % 120.0F;
            if (earCycle < 8.0F) {
                catEarRight.zRot = Mth.sin(earCycle * 0.8F) * 0.22F;
            }
        } else if (outfit == Outfit.PAJAMA) {
            nightcapHang.zRot = -Math.abs(sway) * 1.2F; // outwards only: inwards it would cut into the monitor
            nightcapHang.xRot = sway * 1.2F;
            nightcapPompom.xRot = sway * 0.8F;
        } else if (outfit == Outfit.ROBE) {
            robeBowTails.xRot = -Math.abs(sway) * 1.6F;
        } else if (outfit == Outfit.BEE) {
            // little lazy beats at rest, a buzz while it walks
            float beat = Mth.sin(ageInTicks * 0.25F) * 0.12F + Mth.sin(ageInTicks * 1.8F) * 0.25F * walk;
            beeWingLeft.yRot = -0.45F + beat;
            beeWingRight.yRot = 0.45F - beat;
            beeAntennae.zRot = sway * 0.25F;
        } else if (outfit == Outfit.AXOLOTL) {
            axolotlGillLeft.yRot = -0.4F + sway * 1.6F;
            axolotlGillRight.yRot = 0.4F - sway * 1.6F;
            axolotlTail.yRot = Mth.sin(ageInTicks * 0.10F) * 0.25F + Mth.sin(ageInTicks * 0.35F) * 0.25F * walk;
        } else if (outfit == Outfit.EXPLORER) {
            explorerLantern.xRot = sway * 2.0F;
            explorerLantern.zRot = -Math.abs(sway) * 1.2F; // away from the pack
            explorerScarfTail.xRot = -Math.abs(sway) * 2.0F;
        } else if (outfit == Outfit.MUMMY) {
            mummyStrip.zRot = -Math.abs(sway) * 2.2F;
            mummyStrip.xRot = sway * 1.5F;
            mummyTail.xRot = 0.1F + Math.abs(sway) * 2.5F + 0.35F * walk;
        } else if (outfit == Outfit.PIRATE) {
            pirateSashTail.xRot = -Math.abs(sway) * 2.0F;
            // it keeps watch: a look to one side, a look to the other, and a flap now and then
            float watch = (ageInTicks + id * 31.0F) % 160.0F;
            parrotHead.yRot = watch < 50.0F ? 0.0F : watch < 90.0F ? 0.7F : watch < 130.0F ? -0.7F : 0.0F;
            float flap = watch > 140.0F ? Math.abs(Mth.sin((watch - 140.0F) * 0.9F)) * 1.1F : walk * Math.abs(sway) * 4.0F;
            parrotWingLeft.zRot = -flap;
            parrotWingRight.zRot = flap;
        } else if (outfit == Outfit.NINJA) {
            // the headband flies behind it as it runs
            ninjaTailLong.yRot = 0.45F - 0.3F * walk + sway * 2.0F;
            ninjaTailLong.xRot = -0.35F + 0.35F * walk + sway;
            ninjaTailShort.yRot = 0.25F - 0.1F * walk - sway * 1.6F;
            ninjaTailShort.xRot = -0.7F + 0.5F * walk - sway;
            shuriken.zRot = ageInTicks * 0.02F + limbSwingAmount;
        } else if (outfit == Outfit.WARDEN) {
            float beat = heartbeat(ageInTicks);
            wardenHornLeft.zRot = -0.2F + beat * 0.16F;
            wardenHornRight.zRot = 0.2F - beat * 0.16F;
        }
    }

    /** The warden's heart, 0 to 1: two quick beats, then a rest. */
    private static float heartbeat(float ageInTicks) {
        float t = ageInTicks % 40.0F;
        return t < 8.0F ? Mth.sin(t / 8.0F * Mth.PI) : t >= 11.0F && t < 19.0F ? 0.7F * Mth.sin((t - 11.0F) / 8.0F * Mth.PI) : 0.0F;
    }

    /** Draws the worn outfit as {@link #setup} left it, then whatever shines in the dark again on top. */
    void render(PoseStack pose, MultiBufferSource buffers, int light, Outfit outfit, float ageInTicks) {
        VertexConsumer buffer = buffers.getBuffer(RenderType.entityCutoutNoCull(outfit.texture3d()));
        renderToBuffer(pose, buffer, light, OverlayTexture.NO_OVERLAY);
        if (outfit != Outfit.EXPLORER && outfit != Outfit.WARDEN) return;
        int glow = outfit == Outfit.EXPLORER ? LightTexture.FULL_BRIGHT : LightTexture.pack(
                Math.max(LightTexture.block(light), 6 + Math.round(9 * heartbeat(ageInTicks))), LightTexture.sky(light));
        root.getAllParts().forEach(part -> part.skipDraw = true);
        explorerLantern.skipDraw = wardenSoul.skipDraw = false;
        wardenHornLeft.getChild("tip").skipDraw = wardenHornRight.getChild("tip").skipDraw = false;
        renderToBuffer(pose, buffer, glow, OverlayTexture.NO_OVERLAY);
    }

    ModelPart head() {
        return head;
    }

    ModelPart torso() {
        return torso;
    }
}
