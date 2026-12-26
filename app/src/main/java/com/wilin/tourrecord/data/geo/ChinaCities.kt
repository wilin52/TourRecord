package com.wilin.tourrecord.data.geo

/** 归一化后的城市信息，用于把同一城市的所有照片合并成一个“地点”。 */
data class CityInfo(
    val key: String,
    val displayName: String,
    val address: String,
    val province: String? = null,
)

/** 内置的常用城市索引：没有高德 Key 时也能把照片按城市归类并显示中文城市名。 */
data class OfflineCity(
    val name: String,
    val province: String,
    val adminName: String,
    val latitude: Double,
    val longitude: Double,
) {
    val key: String
        get() = ChinaCities.normalizeCityKey(name) ?: name

    val address: String
        get() = ChinaCities.buildCityAddress(province, adminName, "")

    /** 县级目的地（县/旗/林区/特区）；用于限制县级点的捕获范围。 */
    val isCountyLevel: Boolean
        get() = adminName.endsWith("县") ||
            adminName.endsWith("旗") ||
            adminName.endsWith("林区") ||
            adminName.endsWith("特区")
}

/**
 * 内置中国城市坐标表。高德逆地理成功时会以高德返回的城市为准；
 * 未配置 Key 或逆地理失败时，用最近城市做兜底。
 *
 * 城市坐标取市中心近似值，仅用于归属判断，不用于地图定位。
 */
object ChinaCities {

    private val PROVINCE_NAMES = setOf(
        "北京市", "天津市", "河北省", "山西省", "内蒙古自治区",
        "辽宁省", "吉林省", "黑龙江省", "上海市", "江苏省",
        "浙江省", "安徽省", "福建省", "江西省", "山东省",
        "河南省", "湖北省", "湖南省", "广东省", "广西壮族自治区",
        "海南省", "重庆市", "四川省", "贵州省", "云南省",
        "西藏自治区", "陕西省", "甘肃省", "青海省", "宁夏回族自治区",
        "新疆维吾尔自治区", "香港特别行政区", "澳门特别行政区", "台湾省",
    )

    fun normalizeProvince(name: String?): String? {
        val value = name?.trim().orEmpty()
        return value.takeIf { it in PROVINCE_NAMES }
    }

    fun isProvinceName(name: String?): Boolean = normalizeProvince(name) != null

    private fun city(name: String, province: String, lat: Double, lng: Double) =
        OfflineCity(name, province, "${name}市", lat, lng)

    private fun special(
        name: String,
        province: String,
        adminName: String,
        lat: Double,
        lng: Double,
    ) = OfflineCity(name, province, adminName, lat, lng)

    private val cities: List<OfflineCity> = listOf(
        // 直辖市
        special("北京", "北京市", "北京市", 39.9042, 116.4074),
        special("上海", "上海市", "上海市", 31.2304, 121.4737),
        special("天津", "天津市", "天津市", 39.0842, 117.2009),
        special("重庆", "重庆市", "重庆市", 29.5630, 106.5516),

        // 广东 / 广西 / 海南
        city("广州", "广东省", 23.1291, 113.2644),
        city("深圳", "广东省", 22.5431, 114.0579),
        city("珠海", "广东省", 22.2707, 113.5767),
        city("佛山", "广东省", 23.0215, 113.1214),
        city("东莞", "广东省", 23.0207, 113.7518),
        city("惠州", "广东省", 23.1115, 114.4161),
        city("汕头", "广东省", 23.3541, 116.6819),
        city("湛江", "广东省", 21.2707, 110.3594),
        city("潮州", "广东省", 23.6567, 116.6226),
        city("韶关", "广东省", 24.8104, 113.5975),
        city("肇庆", "广东省", 23.0470, 112.4653),
        city("江门", "广东省", 22.5789, 113.0815),
        city("茂名", "广东省", 21.6633, 110.9255),
        city("梅州", "广东省", 24.2886, 116.1226),
        city("清远", "广东省", 23.6818, 113.0561),
        city("中山", "广东省", 22.5176, 113.3926),
        city("南宁", "广西壮族自治区", 22.8170, 108.3665),
        city("桂林", "广西壮族自治区", 25.2736, 110.2900),
        special("阳朔", "广西壮族自治区", "阳朔县", 24.7785, 110.4966),
        city("柳州", "广西壮族自治区", 24.3146, 109.4281),
        city("北海", "广西壮族自治区", 21.4733, 109.1193),
        city("海口", "海南省", 20.0440, 110.1999),
        city("三亚", "海南省", 18.2528, 109.5119),

        // 浙江 / 江苏 / 安徽 / 福建 / 江西
        city("杭州", "浙江省", 30.2741, 120.1551),
        city("宁波", "浙江省", 29.8683, 121.5440),
        city("温州", "浙江省", 27.9944, 120.6994),
        city("绍兴", "浙江省", 30.0023, 120.5811),
        city("嘉兴", "浙江省", 30.7460, 120.7555),
        city("湖州", "浙江省", 30.8930, 120.0880),
        city("舟山", "浙江省", 29.9853, 122.2072),
        special("义乌", "浙江省", "义乌市", 29.3069, 120.0750),
        city("南京", "江苏省", 32.0603, 118.7969),
        city("苏州", "江苏省", 31.2989, 120.5853),
        city("无锡", "江苏省", 31.4912, 120.3119),
        city("常州", "江苏省", 31.8112, 119.9740),
        city("扬州", "江苏省", 32.3942, 119.4129),
        city("南通", "江苏省", 31.9802, 120.8943),
        city("徐州", "江苏省", 34.2044, 117.2858),
        city("合肥", "安徽省", 31.8206, 117.2272),
        city("黄山", "安徽省", 29.7147, 118.3376),
        city("芜湖", "安徽省", 31.3525, 118.4331),
        city("福州", "福建省", 26.0745, 119.2965),
        city("厦门", "福建省", 24.4798, 118.0894),
        city("泉州", "福建省", 24.8741, 118.6757),
        city("龙岩", "福建省", 25.0750, 117.0170),
        special("连城县", "福建省", "龙岩市连城县", 25.7100, 116.7500),
        special("武夷山", "福建省", "武夷山市", 27.7565, 118.0353),
        city("南昌", "江西省", 28.6820, 115.8579),
        city("景德镇", "江西省", 29.2688, 117.1784),
        city("九江", "江西省", 29.7051, 116.0019),

        // 湖北 / 湖南 / 河南 / 山东
        city("武汉", "湖北省", 30.5928, 114.3055),
        city("宜昌", "湖北省", 30.6919, 111.2865),
        special("恩施", "湖北省", "恩施土家族苗族自治州", 30.2720, 109.4882),
        city("长沙", "湖南省", 28.2282, 112.9388),
        city("张家界", "湖南省", 29.1168, 110.4791),
        special("凤凰", "湖南省", "凤凰县", 27.9483, 109.5998),
        city("郑州", "河南省", 34.7466, 113.6254),
        city("洛阳", "河南省", 34.6197, 112.4540),
        city("开封", "河南省", 34.7972, 114.3070),
        city("安阳", "河南省", 36.0977, 114.3931),
        city("济南", "山东省", 36.6512, 117.1201),
        city("青岛", "山东省", 36.0671, 120.3826),
        city("烟台", "山东省", 37.4638, 121.4479),
        city("威海", "山东省", 37.5131, 122.1204),
        city("泰安", "山东省", 36.2003, 117.0870),
        special("曲阜", "山东省", "曲阜市", 35.5808, 116.9865),

        // 山西 / 河北 / 辽宁 / 吉林 / 黑龙江 / 内蒙古
        city("太原", "山西省", 37.8706, 112.5489),
        city("大同", "山西省", 40.0768, 113.3001),
        special("平遥", "山西省", "平遥县", 37.1896, 112.1746),
        special("五台山", "山西省", "五台县", 38.7275, 113.5960),
        city("石家庄", "河北省", 38.0428, 114.5149),
        city("承德", "河北省", 40.9515, 117.9634),
        city("秦皇岛", "河北省", 39.9354, 119.6005),
        city("保定", "河北省", 38.8739, 115.4646),
        city("沈阳", "辽宁省", 41.8057, 123.4315),
        city("大连", "辽宁省", 38.9140, 121.6147),
        city("丹东", "辽宁省", 40.0008, 124.3547),
        city("长春", "吉林省", 43.8171, 125.3235),
        city("延吉", "吉林省", 42.8913, 129.5089),
        city("哈尔滨", "黑龙江省", 45.8038, 126.5350),
        special("漠河", "黑龙江省", "漠河市", 52.9720, 122.5387),
        city("呼和浩特", "内蒙古自治区", 40.8426, 111.7492),
        city("包头", "内蒙古自治区", 40.6574, 109.8404),
        city("鄂尔多斯", "内蒙古自治区", 39.6086, 109.7810),
        city("呼伦贝尔", "内蒙古自治区", 49.2122, 119.7658),

        // 陕西 / 甘肃 / 青海 / 宁夏 / 新疆 / 西藏
        city("西安", "陕西省", 34.3416, 108.9398),
        city("延安", "陕西省", 36.5853, 109.4898),
        city("汉中", "陕西省", 33.0675, 107.0233),
        city("兰州", "甘肃省", 36.0611, 103.8343),
        special("敦煌", "甘肃省", "敦煌市", 40.1421, 94.6619),
        special("嘉峪关", "甘肃省", "嘉峪关市", 39.7729, 98.2891),
        city("西宁", "青海省", 36.6171, 101.7782),
        special("青海湖", "青海省", "共和县", 36.8965, 100.1810),
        city("银川", "宁夏回族自治区", 38.4872, 106.2309),
        city("中卫", "宁夏回族自治区", 37.5000, 105.1896),
        city("乌鲁木齐", "新疆维吾尔自治区", 43.8256, 87.6168),
        special("喀什", "新疆维吾尔自治区", "喀什市", 39.4704, 75.9898),
        special("吐鲁番", "新疆维吾尔自治区", "吐鲁番市", 42.9513, 89.1895),
        special("伊犁", "新疆维吾尔自治区", "伊犁哈萨克自治州", 43.9169, 81.3241),
        city("拉萨", "西藏自治区", 29.6520, 91.1721),
        city("林芝", "西藏自治区", 29.6489, 94.3611),
        city("日喀则", "西藏自治区", 29.2675, 88.8810),

        // 云南 / 贵州 / 四川
        city("昆明", "云南省", 25.0389, 102.7183),
        special("大理", "云南省", "大理白族自治州", 25.6065, 100.2676),
        city("丽江", "云南省", 26.8721, 100.2299),
        special("西双版纳", "云南省", "西双版纳傣族自治州", 22.0017, 100.7978),
        special("香格里拉", "云南省", "迪庆藏族自治州", 27.8253, 99.7065),
        special("腾冲", "云南省", "腾冲市", 25.0203, 98.4979),
        city("贵阳", "贵州省", 26.6470, 106.6302),
        city("遵义", "贵州省", 27.7257, 106.9275),
        city("安顺", "贵州省", 26.2531, 105.9476),
        special("凯里", "贵州省", "黔东南苗族侗族自治州", 26.5834, 107.9815),
        city("成都", "四川省", 30.5728, 104.0668),
        city("乐山", "四川省", 29.5521, 103.7656),
        city("绵阳", "四川省", 31.4675, 104.6796),
        special("九寨沟", "四川省", "九寨沟县", 33.2521, 103.9186),
        special("黄龙", "四川省", "松潘县", 32.7544, 103.8238),
        special("稻城", "四川省", "稻城县", 29.0379, 100.2981),
        special("康定", "四川省", "甘孜藏族自治州", 30.0498, 101.9625),
        special("色达", "四川省", "色达县", 32.2681, 100.3327),
        special("峨眉山", "四川省", "峨眉山市", 29.6012, 103.4844),
        special("都江堰", "四川省", "都江堰市", 31.0026, 103.6194),

        // 常见县级目的地（按城市/县城聚合，避免一个目的地出现多个点）
        special("平潭", "福建省", "平潭县", 25.5036, 119.7906),
        special("霞浦", "福建省", "霞浦县", 26.8857, 120.0054),
        special("泰宁", "福建省", "泰宁县", 26.9000, 117.1800),
        special("东山", "福建省", "东山县", 23.7000, 117.4300),
        special("婺源", "江西省", "婺源县", 29.2476, 117.8618),
        special("玉山", "江西省", "玉山县", 28.6800, 118.2400),
        special("庐山", "江西省", "庐山市", 29.5500, 115.9800),
        special("井冈山", "江西省", "井冈山市", 26.5700, 114.1700),
        special("黟县", "安徽省", "黟县", 29.9246, 117.9422),
        special("桐庐", "浙江省", "桐庐县", 29.7935, 119.6910),
        special("淳安", "浙江省", "淳安县", 29.6089, 119.0420),
        special("安吉", "浙江省", "安吉县", 30.6380, 119.6800),
        special("德清", "浙江省", "德清县", 30.5420, 119.9770),
        special("嘉善", "浙江省", "嘉善县", 30.8290, 120.9210),
        special("嵊泗", "浙江省", "嵊泗县", 30.7260, 122.4510),
        special("永嘉", "浙江省", "永嘉县", 28.1530, 120.6900),
        special("神农架", "湖北省", "神农架林区", 31.7400, 110.6700),
        special("丹江口", "湖北省", "丹江口市", 32.5400, 111.5100),
        special("宁蒗", "云南省", "宁蒗县", 27.2800, 100.8500),
        special("乌兰", "青海省", "乌兰县", 36.7800, 99.0800),
        special("临泽", "甘肃省", "临泽县", 39.1500, 100.1600),
        special("额济纳", "内蒙古自治区", "额济纳旗", 41.9600, 101.0700),
        special("阿尔山", "内蒙古自治区", "阿尔山市", 47.1800, 119.9400),
        special("安图", "吉林省", "安图县", 42.5700, 128.9000),
        special("海林", "黑龙江省", "海林市", 44.5700, 129.3800),
        city("张掖", "甘肃省", 38.9300, 100.4500),
        city("日照", "山东省", 35.4200, 119.5300),
        city("漳州", "福建省", 24.5130, 117.6470),
        city("莆田", "福建省", 25.4310, 119.0070),
        city("宁德", "福建省", 26.6650, 119.5480),

        // 港澳台
        special("香港", "香港特别行政区", "香港特别行政区", 22.3193, 114.1694),
        special("澳门", "澳门特别行政区", "澳门特别行政区", 22.1987, 113.5439),
        city("台北", "台湾省", 25.0330, 121.5654),
        city("高雄", "台湾省", 22.6273, 120.3014),
        special("花莲", "台湾省", "花莲县", 23.9910, 121.6112),
    )

    /** 找到距离坐标最近的城市；超过 [maxDistanceMeters] 认为不在城市附近。 */
    fun nearest(
        latitude: Double,
        longitude: Double,
        maxDistanceMeters: Double = 70_000.0,
    ): OfflineCity? {
        var best: OfflineCity? = null
        var bestDistance = Double.MAX_VALUE
        for (city in cities) {
            val distance = GeoUtils.distanceMeters(
                latitude, longitude, city.latitude, city.longitude,
            )
            if (distance <= maxDistanceMeters && distance < bestDistance) {
                bestDistance = distance
                best = city
            }
        }
        // 县级点只在附近 30 km 内生效；再远交给逆地理识别，避免把邻县误归到本县。
        if (best != null && best.isCountyLevel && bestDistance > 30_000.0) return null
        return best
    }

    /** 省级聚合兜底：找不到城市时，按最近城市推断所属省份。 */
    fun nearestProvince(latitude: Double, longitude: Double): String? {
        if (latitude !in 18.0..54.0 || longitude !in 73.0..136.0) return null
        return cities.minByOrNull { city ->
            GeoUtils.distanceMeters(latitude, longitude, city.latitude, city.longitude)
        }?.province
    }

    fun byKey(key: String): OfflineCity? = cities.firstOrNull { it.key == key }

    /** 城市名搜索，供“修改位置”对话框提供候选。 */
    fun search(query: String, limit: Int = 6): List<OfflineCity> {
        val raw = query.trim()
        if (raw.isEmpty()) return emptyList()
        val keyword = normalizeCityKey(raw) ?: raw
        return cities.asSequence()
            .filter {
                it.name.contains(keyword) ||
                    it.adminName.contains(keyword) ||
                    it.province.contains(keyword)
            }
            .distinctBy { it.key }
            .take(limit)
            .toList()
    }

    /** “深圳市” -> “深圳”；“平潭县” -> “平潭”；自治州等名称保持不变。 */
    fun normalizeCityKey(raw: String?): String? {
        val value = raw?.trim().orEmpty()
        if (value.isEmpty() || value == "[]") return null
        if (value.startsWith("香港")) return "香港"
        if (value.startsWith("澳门")) return "澳门"
        return value.removeSuffix("市").removeSuffix("县").trim().ifBlank { null }
    }

    fun buildCityAddress(province: String?, city: String?, formatted: String?): String {
        val p = province?.trim().orEmpty()
        val c = city?.trim().orEmpty()
        val f = formatted?.trim().orEmpty()
        return when {
            p.isBlank() && c.isBlank() -> f
            p.isBlank() -> c
            c.isBlank() || c == p -> p
            else -> p + c
        }
    }
}
