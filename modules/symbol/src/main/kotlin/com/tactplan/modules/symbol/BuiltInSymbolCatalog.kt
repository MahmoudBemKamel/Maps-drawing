package com.tactplan.modules.symbol

import com.tactplan.core.model.*

/**
 * Built-in catalog of educational, simulation, geographic, and NATO/APP-6 inspired tactical symbols.
 * Coordinates inside SymbolPrimitive use normalized 0f..100f space.
 */
object BuiltInSymbolCatalog {

    val symbols: List<TacticalSymbol> = listOf(
        // --- POINTS ---
        TacticalSymbol(
            id = "sym_pt_waypoint",
            nameAr = "نقطة توجيه",
            nameEn = "Waypoint",
            category = SymbolCategory.POINTS,
            affiliation = SymbolAffiliation.NEUTRAL,
            defaultColorArgb = 0xFF0284C7,
            primitives = listOf(
                SymbolPrimitive.Circle(50f, 45f, 24f, 0xFF0284C7, 4f, filled = false),
                SymbolPrimitive.Circle(50f, 45f, 8f, 0xFF0284C7, 2f, filled = true),
                SymbolPrimitive.Line(50f, 69f, 50f, 90f, 0xFF0284C7, 4f)
            )
        ),
        TacticalSymbol(
            id = "sym_pt_checkpoint",
            nameAr = "نقطة فحص / تحقق",
            nameEn = "Checkpoint",
            category = SymbolCategory.POINTS,
            affiliation = SymbolAffiliation.NEUTRAL,
            defaultColorArgb = 0xFF7C3AED,
            primitives = listOf(
                SymbolPrimitive.Rect(20f, 20f, 80f, 80f, 0xFF7C3AED, 4f),
                SymbolPrimitive.Text(50f, 60f, "CP", 0.34f, 0xFF7C3AED)
            )
        ),
        TacticalSymbol(
            id = "sym_pt_rally",
            nameAr = "نقطة تجمع",
            nameEn = "Rally Point",
            category = SymbolCategory.POINTS,
            affiliation = SymbolAffiliation.FRIENDLY,
            defaultColorArgb = 0xFF0D9488,
            primitives = listOf(
                SymbolPrimitive.Circle(50f, 50f, 32f, 0xFF0D9488, 4f),
                SymbolPrimitive.Text(50f, 59f, "RP", 0.32f, 0xFF0D9488)
            )
        ),

        // --- UNITS (APP-6 / MIL-STD-2525 Educational Simulation Frames) ---
        TacticalSymbol(
            id = "sym_unit_infantry_friendly",
            nameAr = "وحدة مشاة (صديقة)",
            nameEn = "Infantry Unit (Friendly)",
            category = SymbolCategory.UNITS,
            affiliation = SymbolAffiliation.FRIENDLY,
            defaultColorArgb = 0xFF0284C7,
            primitives = listOf(
                SymbolPrimitive.Rect(15f, 25f, 85f, 75f, 0xFF0284C7, 4.5f),
                SymbolPrimitive.Line(15f, 25f, 85f, 75f, 0xFF0284C7, 3.5f),
                SymbolPrimitive.Line(85f, 25f, 15f, 75f, 0xFF0284C7, 3.5f)
            )
        ),
        TacticalSymbol(
            id = "sym_unit_armor_friendly",
            nameAr = "وحدة مدرعة (صديقة)",
            nameEn = "Armored Unit (Friendly)",
            category = SymbolCategory.UNITS,
            affiliation = SymbolAffiliation.FRIENDLY,
            defaultColorArgb = 0xFF0284C7,
            primitives = listOf(
                SymbolPrimitive.Rect(15f, 25f, 85f, 75f, 0xFF0284C7, 4.5f),
                SymbolPrimitive.Rect(28f, 38f, 72f, 62f, 0xFF0284C7, 3.5f),
                SymbolPrimitive.Circle(34f, 50f, 10f, 0xFF0284C7, 3f),
                SymbolPrimitive.Circle(66f, 50f, 10f, 0xFF0284C7, 3f)
            )
        ),
        TacticalSymbol(
            id = "sym_unit_recon_friendly",
            nameAr = "وحدة استطلاع (صديقة)",
            nameEn = "Reconnaissance Unit",
            category = SymbolCategory.UNITS,
            affiliation = SymbolAffiliation.FRIENDLY,
            defaultColorArgb = 0xFF0284C7,
            primitives = listOf(
                SymbolPrimitive.Rect(15f, 25f, 85f, 75f, 0xFF0284C7, 4.5f),
                SymbolPrimitive.Line(15f, 75f, 85f, 25f, 0xFF0284C7, 4f)
            )
        ),
        TacticalSymbol(
            id = "sym_unit_opposing_sim",
            nameAr = "وحدة محاكاة (الطرف المقابل)",
            nameEn = "Opposing Simulation Unit",
            category = SymbolCategory.UNITS,
            affiliation = SymbolAffiliation.OPPOSING,
            defaultColorArgb = 0xFFDC2626,
            primitives = listOf(
                SymbolPrimitive.SvgPath("M 50 12 L 88 50 L 50 88 L 12 50 Z", 100f, 0xFFDC2626, 4.5f),
                SymbolPrimitive.Line(32f, 32f, 68f, 68f, 0xFFDC2626, 3.5f),
                SymbolPrimitive.Line(68f, 32f, 32f, 68f, 0xFFDC2626, 3.5f)
            )
        ),
        TacticalSymbol(
            id = "sym_unit_medical",
            nameAr = "وحدة طبية / إسعاف",
            nameEn = "Medical Unit",
            category = SymbolCategory.UNITS,
            affiliation = SymbolAffiliation.FRIENDLY,
            defaultColorArgb = 0xFF16A34A,
            primitives = listOf(
                SymbolPrimitive.Rect(15f, 25f, 85f, 75f, 0xFF16A34A, 4.5f),
                SymbolPrimitive.Line(50f, 32f, 50f, 68f, 0xFF16A34A, 5f),
                SymbolPrimitive.Line(32f, 50f, 68f, 50f, 0xFF16A34A, 5f)
            )
        ),

        // --- VEHICLES ---
        TacticalSymbol(
            id = "sym_veh_transport",
            nameAr = "مركبة نقل",
            nameEn = "Transport Vehicle",
            category = SymbolCategory.VEHICLES,
            affiliation = SymbolAffiliation.NEUTRAL,
            defaultColorArgb = 0xFF2563EB,
            primitives = listOf(
                SymbolPrimitive.Rect(18f, 32f, 82f, 66f, 0xFF2563EB, 4f),
                SymbolPrimitive.Circle(32f, 72f, 8f, 0xFF2563EB, 3.5f),
                SymbolPrimitive.Circle(68f, 72f, 8f, 0xFF2563EB, 3.5f)
            )
        ),
        TacticalSymbol(
            id = "sym_veh_uav",
            nameAr = "طائرة مسيرة استطلاعية",
            nameEn = "Survey UAV",
            category = SymbolCategory.VEHICLES,
            affiliation = SymbolAffiliation.FRIENDLY,
            defaultColorArgb = 0xFF0284C7,
            primitives = listOf(
                SymbolPrimitive.SvgPath("M 50 18 L 82 65 L 50 54 L 18 65 Z", 100f, 0xFF0284C7, 4f, filled = false),
                SymbolPrimitive.Line(50f, 54f, 50f, 85f, 0xFF0284C7, 3.5f)
            )
        ),
        TacticalSymbol(
            id = "sym_veh_heli",
            nameAr = "مروحية إخلاء / نقل",
            nameEn = "Utility Helicopter",
            category = SymbolCategory.VEHICLES,
            affiliation = SymbolAffiliation.NEUTRAL,
            defaultColorArgb = 0xFF059669,
            primitives = listOf(
                SymbolPrimitive.Line(15f, 25f, 85f, 25f, 0xFF059669, 4f),
                SymbolPrimitive.Line(50f, 25f, 50f, 40f, 0xFF059669, 3.5f),
                SymbolPrimitive.Circle(50f, 55f, 18f, 0xFF059669, 4f),
                SymbolPrimitive.Line(28f, 80f, 72f, 80f, 0xFF059669, 3.5f)
            )
        ),

        // --- POSITIONS ---
        TacticalSymbol(
            id = "sym_pos_defensive",
            nameAr = "موقع تمركز",
            nameEn = "Staging Position",
            category = SymbolCategory.POSITIONS,
            affiliation = SymbolAffiliation.FRIENDLY,
            defaultColorArgb = 0xFF1D4ED8,
            primitives = listOf(
                SymbolPrimitive.SvgPath("M 20 75 L 20 35 L 50 18 L 80 35 L 80 75", 100f, 0xFF1D4ED8, 4.5f)
            )
        ),
        TacticalSymbol(
            id = "sym_pos_supply",
            nameAr = "نقطة إمداد",
            nameEn = "Supply Point",
            category = SymbolCategory.POSITIONS,
            affiliation = SymbolAffiliation.NEUTRAL,
            defaultColorArgb = 0xFFD97706,
            primitives = listOf(
                SymbolPrimitive.Rect(20f, 25f, 80f, 75f, 0xFFD97706, 4f),
                SymbolPrimitive.Line(20f, 62f, 80f, 62f, 0xFFD97706, 3.5f),
                SymbolPrimitive.Text(50f, 50f, "SUP", 0.25f, 0xFFD97706)
            )
        ),

        // --- FACILITIES ---
        TacticalSymbol(
            id = "sym_fac_base",
            nameAr = "منشأة لوجستية",
            nameEn = "Logistics Facility",
            category = SymbolCategory.FACILITIES,
            affiliation = SymbolAffiliation.NEUTRAL,
            defaultColorArgb = 0xFF334155,
            primitives = listOf(
                SymbolPrimitive.Rect(18f, 28f, 82f, 80f, 0xFF334155, 4f),
                SymbolPrimitive.SvgPath("M 18 28 L 50 12 L 82 28", 100f, 0xFF334155, 4f),
                SymbolPrimitive.Rect(40f, 52f, 60f, 80f, 0xFF334155, 3f)
            )
        ),
        TacticalSymbol(
            id = "sym_fac_comms",
            nameAr = "برج اتصالات",
            nameEn = "Comms Relay",
            category = SymbolCategory.FACILITIES,
            affiliation = SymbolAffiliation.NEUTRAL,
            defaultColorArgb = 0xFF0891B2,
            primitives = listOf(
                SymbolPrimitive.SvgPath("M 30 85 L 50 22 L 70 85 Z", 100f, 0xFF0891B2, 4f),
                SymbolPrimitive.Circle(50f, 22f, 7f, 0xFF0891B2, 2f, filled = true),
                SymbolPrimitive.Circle(50f, 22f, 16f, 0xFF0891B2, 2.5f, filled = false)
            )
        ),

        // --- COMMAND CENTERS ---
        TacticalSymbol(
            id = "sym_cmd_hq",
            nameAr = "مركز قيادة رئيسي",
            nameEn = "Main Command Center",
            category = SymbolCategory.COMMAND_CENTERS,
            affiliation = SymbolAffiliation.FRIENDLY,
            defaultColorArgb = 0xFF1E40AF,
            primitives = listOf(
                SymbolPrimitive.Rect(20f, 20f, 80f, 60f, 0xFF1E40AF, 4.5f),
                SymbolPrimitive.Line(20f, 60f, 20f, 92f, 0xFF1E40AF, 4.5f),
                SymbolPrimitive.Text(50f, 47f, "HQ", 0.30f, 0xFF1E40AF)
            )
        ),
        TacticalSymbol(
            id = "sym_cmd_tactical",
            nameAr = "مركز عمليات ميداني",
            nameEn = "Field Ops Center",
            category = SymbolCategory.COMMAND_CENTERS,
            affiliation = SymbolAffiliation.FRIENDLY,
            defaultColorArgb = 0xFF0369A1,
            primitives = listOf(
                SymbolPrimitive.Rect(18f, 24f, 82f, 66f, 0xFF0369A1, 4f),
                SymbolPrimitive.Line(18f, 66f, 18f, 90f, 0xFF0369A1, 4f),
                SymbolPrimitive.Text(50f, 52f, "OPS", 0.25f, 0xFF0369A1)
            )
        ),

        // --- OBSERVATION POSTS ---
        TacticalSymbol(
            id = "sym_op_standard",
            nameAr = "نقطة مراقبة",
            nameEn = "Observation Post",
            category = SymbolCategory.OBSERVATION_POSTS,
            affiliation = SymbolAffiliation.FRIENDLY,
            defaultColorArgb = 0xFF0F766E,
            primitives = listOf(
                SymbolPrimitive.SvgPath("M 50 18 L 82 78 L 18 78 Z", 100f, 0xFF0F766E, 4.5f),
                SymbolPrimitive.Circle(50f, 56f, 9f, 0xFF0F766E, 2f, filled = true)
            )
        ),
        TacticalSymbol(
            id = "sym_op_sensor",
            nameAr = "محطة رصد / استشعار",
            nameEn = "Sensor Station",
            category = SymbolCategory.OBSERVATION_POSTS,
            affiliation = SymbolAffiliation.NEUTRAL,
            defaultColorArgb = 0xFF7C3AED,
            primitives = listOf(
                SymbolPrimitive.Circle(50f, 50f, 28f, 0xFF7C3AED, 4f),
                SymbolPrimitive.Arrow(50f, 50f, 78f, 24f, 0xFF7C3AED, 3.5f)
            )
        ),

        // --- ZONES ---
        TacticalSymbol(
            id = "sym_zone_lz",
            nameAr = "منطقة هبوط (LZ)",
            nameEn = "Landing Zone",
            category = SymbolCategory.ZONES,
            affiliation = SymbolAffiliation.NEUTRAL,
            defaultColorArgb = 0xFF15803D,
            primitives = listOf(
                SymbolPrimitive.Circle(50f, 50f, 34f, 0xFF15803D, 4f),
                SymbolPrimitive.Text(50f, 59f, "LZ", 0.30f, 0xFF15803D)
            )
        ),
        TacticalSymbol(
            id = "sym_zone_hazard",
            nameAr = "منطقة محظورة / خطر",
            nameEn = "Restricted Zone",
            category = SymbolCategory.ZONES,
            affiliation = SymbolAffiliation.OPPOSING,
            defaultColorArgb = 0xFFDC2626,
            primitives = listOf(
                SymbolPrimitive.SvgPath("M 50 16 L 86 80 L 14 80 Z", 100f, 0xFFDC2626, 4.5f),
                SymbolPrimitive.Text(50f, 70f, "!", 0.40f, 0xFFDC2626)
            )
        ),

        // --- GEOGRAPHIC ---
        TacticalSymbol(
            id = "sym_geo_peak",
            nameAr = "قمة جبلية / مرتفع",
            nameEn = "Elevation Peak",
            category = SymbolCategory.GEOGRAPHIC,
            affiliation = SymbolAffiliation.GEOGRAPHIC,
            defaultColorArgb = 0xFF78350F,
            primitives = listOf(
                SymbolPrimitive.SvgPath("M 14 80 L 45 26 L 62 56 L 72 42 L 88 80 Z", 100f, 0xFF78350F, 4f)
            )
        ),
        TacticalSymbol(
            id = "sym_geo_bridge",
            nameAr = "جسر / معبر",
            nameEn = "Bridge Crossing",
            category = SymbolCategory.GEOGRAPHIC,
            affiliation = SymbolAffiliation.GEOGRAPHIC,
            defaultColorArgb = 0xFF475569,
            primitives = listOf(
                SymbolPrimitive.Line(14f, 32f, 86f, 32f, 0xFF475569, 4.5f),
                SymbolPrimitive.Line(14f, 68f, 86f, 68f, 0xFF475569, 4.5f),
                SymbolPrimitive.Line(28f, 32f, 28f, 68f, 0xFF475569, 4f),
                SymbolPrimitive.Line(72f, 32f, 72f, 68f, 0xFF475569, 4f)
            )
        ),
        TacticalSymbol(
            id = "sym_geo_airfield",
            nameAr = "مهبط / مطار",
            nameEn = "Airfield",
            category = SymbolCategory.GEOGRAPHIC,
            affiliation = SymbolAffiliation.GEOGRAPHIC,
            defaultColorArgb = 0xFF0369A1,
            primitives = listOf(
                SymbolPrimitive.Circle(50f, 50f, 34f, 0xFF0369A1, 3.5f),
                SymbolPrimitive.Line(50f, 22f, 50f, 78f, 0xFF0369A1, 5f),
                SymbolPrimitive.Line(28f, 48f, 72f, 48f, 0xFF0369A1, 4.5f),
                SymbolPrimitive.Line(38f, 70f, 62f, 70f, 0xFF0369A1, 3.5f)
            )
        )
    )

    fun findById(id: String?, customSymbols: List<TacticalSymbol>): TacticalSymbol? {
        if (id == null) return null
        return customSymbols.firstOrNull { it.id == id } ?: symbols.firstOrNull { it.id == id }
    }
}
