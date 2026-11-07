package com.wadii.core.i18n.ar

/** Marketplace: home, providers and their public pages, promotional offers, following (features/marketplace). */
internal val marketplaceAr: Map<String, String> = mapOf(
    // Week days and opening hours (domain/marketplace/MarketplaceRules.kt)
    "Monday" to "الاثنين",
    "Tuesday" to "الثلاثاء",
    "Wednesday" to "الأربعاء",
    "Thursday" to "الخميس",
    "Friday" to "الجمعة",
    "Saturday" to "السبت",
    "Sunday" to "الأحد",
    "Day {0}" to "اليوم {0}",
    "{0} to {1}" to "{0} إلى {1}",
    ", " to "، ",
    "{0} km" to "{0} كم",
    "{0} (+{1} more)" to "{0} (+{1} أخرى)",

    // Cards
    "New" to "جديد",
    "Verified" to "موثّق",
    "{0} out of 5 stars" to "{0} من 5 نجوم",
    "Open {0}" to "فتح {0}",
    "{0} follower" to "{0} متابع",
    "{0} followers" to "{0} متابعين",
    "+{0} more" to "+{0} أخرى",
    "No branch listed" to "لا توجد فروع مسجلة",
    "Taking orders" to "يستقبل الطلبات",
    "Not taking orders" to "لا يستقبل الطلبات",
    "Remove from saved offers" to "إزالة من العروض المحفوظة",
    "Save this offer" to "حفظ هذا العرض",
    "Ended {0}" to "انتهى في {0}",
    "Until {0}" to "حتى {0}",
    "No end date" to "بدون تاريخ انتهاء",

    // Home
    "Hi {0}" to "أهلاً {0}",
    "Hi there" to "أهلاً بك",
    "What does your car need?" to "ماذا تحتاج سيارتك؟",
    "Post one request. Verified providers who cover the job reply with a price, and you choose." to
        "انشر طلبًا واحدًا، وستصلك عروض أسعار من ورش موثّقة تقدّم الخدمة، والاختيار لك.",
    "Browse verified providers, their ratings, policies and current offers." to
        "تصفّح مقدمي الخدمة الموثّقين وتقييماتهم وسياساتهم وعروضهم الحالية.",
    "Start a request" to "ابدأ طلبًا",
    "Browse providers" to "تصفّح مقدمي الخدمة",
    "My orders" to "طلباتي",
    "Offers, payments and progress" to "العروض والمدفوعات وسير العمل",
    "Saved offers" to "العروض المحفوظة",
    "Promotions you kept" to "العروض الترويجية التي حفظتها",
    "Following" to "المتابَعون",
    "Providers you follow" to "مقدمو الخدمة الذين تتابعهم",
    "Browse by service" to "تصفّح حسب الخدمة",
    "Featured" to "مميز",
    "Top rated providers" to "الأعلى تقييمًا",
    "See all" to "عرض الكل",
    "No verified providers yet" to "لا يوجد مقدمو خدمة موثّقون بعد",
    "Post a request anyway: providers who join later can still answer it." to
        "انشر طلبك على أي حال: مقدمو الخدمة الذين ينضمون لاحقًا يمكنهم الرد عليه.",
    "Check back soon." to "تابعنا قريبًا.",
    "Current offers" to "العروض الحالية",
    "No offers right now" to "لا توجد عروض حاليًا",
    "Providers publish promotions here. Browse providers in the meantime." to
        "ينشر مقدمو الخدمة عروضهم الترويجية هنا. تصفّح مقدمي الخدمة في الأثناء.",
    "{0} (opens in a new tab)" to "{0} (يُفتح في علامة تبويب جديدة)",
    "Sponsored" to "إعلان ممول",

    // Toasts
    "Offer saved" to "تم حفظ العرض",
    "Removed from saved offers" to "تمت الإزالة من العروض المحفوظة",
    "You follow this provider" to "أنت الآن تتابع مقدم الخدمة هذا",
    "Unfollowed" to "تم إلغاء المتابعة",
    "Unfollowed {0}" to "تم إلغاء متابعة {0}",

    // Following
    "Providers you follow. Open one to see their offers and request a quote." to
        "مقدمو الخدمة الذين تتابعهم. افتح أحدهم لترى عروضه وتطلب عرض سعر.",
    "You don't follow anyone yet" to "أنت لا تتابع أحدًا بعد",
    "Follow a provider from their page to keep them here." to "تابع مقدم خدمة من صفحته ليظهر هنا.",
    "Unfollow" to "إلغاء المتابعة",

    // Offers
    "Offers" to "العروض",
    "Promotions from providers, ending soonest first. Save the ones you want to come back to." to
        "عروض ترويجية من مقدمي الخدمة، الأقرب انتهاءً أولًا. احفظ ما تريد الرجوع إليه.",
    "Filter by service" to "تصفية حسب الخدمة",
    "All services" to "كل الخدمات",
    "No offers for this service" to "لا توجد عروض لهذه الخدمة",
    "Pick another service, or show all offers." to "اختر خدمة أخرى، أو اعرض كل العروض.",
    "Providers publish promotions here. Check back soon." to "ينشر مقدمو الخدمة عروضهم الترويجية هنا. تابعنا قريبًا.",
    "Promotions you kept. Tap the bookmark to remove one." to "العروض الترويجية التي حفظتها. اضغط على علامة الحفظ لإزالة أي منها.",
    "No saved offers" to "لا توجد عروض محفوظة",
    "Save a promotion with its bookmark to find it here." to "احفظ عرضًا ترويجيًا بعلامة الحفظ لتجده هنا.",
    "Browse offers" to "تصفّح العروض",

    // Providers list
    "Providers" to "مقدمو الخدمة",
    "Verified providers, best rated first. Open one to see branches, policies and reviews." to
        "مقدمو خدمة موثّقون، الأعلى تقييمًا أولًا. افتح أحدهم لترى الفروع والسياسات والتقييمات.",
    "Distances on" to "المسافات ظاهرة",
    "Locating" to "جارٍ تحديد الموقع",
    "Use my location" to "استخدم موقعي",
    "Search providers by name" to "ابحث عن مقدمي الخدمة بالاسم",
    "No provider matches" to "لا يوجد مقدم خدمة مطابق",
    "Try another name or service. You can also post a request and let providers come to you." to
        "جرّب اسمًا أو خدمة أخرى. ويمكنك أيضًا نشر طلب وترك مقدمي الخدمة يتواصلون معك.",
    "This browser can't share a location." to "هذا المتصفح لا يستطيع مشاركة الموقع.",
    "Location permission was denied." to "تم رفض إذن الوصول إلى الموقع.",
    "Couldn't get your location. Try again." to "تعذّر تحديد موقعك. حاول مرة أخرى.",

    // Provider public page
    "Back" to "رجوع",
    "About" to "نبذة",
    "Services" to "الخدمات",
    "Links" to "الروابط",
    "Branches" to "الفروع",
    "Ask about the location in the order chat once you accept an offer." to "اسأل عن العنوان في محادثة الطلب بعد قبول العرض.",
    "Policies" to "السياسات",
    "These terms apply to orders with this provider. The version in force when you accept an offer is kept with the order." to
        "تنطبق هذه الشروط على الطلبات مع مقدم الخدمة هذا. ويُحفظ الإصدار الساري وقت قبولك للعرض مع الطلب.",
    "No policies published" to "لا توجد سياسات منشورة",
    "Platform rules still apply to every order." to "تظل قواعد المنصة سارية على كل طلب.",
    "No offers from this provider" to "لا توجد عروض من مقدم الخدمة هذا",
    "Publish promotions from your business workspace." to "انشر العروض الترويجية من مساحة عمل نشاطك التجاري.",
    "Follow this provider to find them again when they publish one." to "تابع مقدم الخدمة هذا لتجده بسهولة عندما ينشر عرضًا.",
    "Review removed." to "أُزيل التقييم.",
    "Delete this review?" to "حذف هذا التقييم؟",
    "It's removed from the provider's page and their average is recalculated." to "سيُزال من صفحة مقدم الخدمة ويُعاد حساب متوسط تقييمه.",
    "Delete review" to "حذف التقييم",
    "Platform policies" to "سياسات المنصة",
    "The terms that apply when a provider hasn't published their own." to "الشروط المطبقة عندما لا ينشر مقدم الخدمة شروطه الخاصة.",
    "No platform policies published" to "لم تُنشر سياسات للمنصة",
    "Reviews" to "التقييمات",
    "No reviews yet" to "لا توجد تقييمات بعد",
    "Customers can review a provider after a completed order." to "يمكن للعملاء تقييم مقدم الخدمة بعد اكتمال الطلب.",
    "Edited" to "معدّل",
    "Follow" to "متابعة",
    "Request a quote from {0}" to "اطلب عرض سعر من {0}",
    "This is how customers see your profile. You can't follow or order from yourself." to
        "هكذا يرى العملاء ملفك. لا يمكنك متابعة نفسك أو الطلب منها.",
    "This provider isn't taking orders right now. You can still follow them or post a general request." to
        "مقدم الخدمة هذا لا يستقبل طلبات حاليًا. لا يزال بإمكانك متابعته أو نشر طلب عام.",
    "Branch" to "الفرع",
    "Open in maps" to "فتح في الخرائط",
    "Schedule unknown" to "مواعيد العمل غير معروفة",
    "Closed" to "مغلق",
    "Provider policy v{0}" to "سياسة مقدم الخدمة، الإصدار {0}",
    "Provider policy" to "سياسة مقدم الخدمة",
    "Platform default" to "افتراضي المنصة",
)
