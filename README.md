# Shadow FF Voice

গেমিং আর কলের ফ্লোটিং সাউন্ডবোর্ড — **MEHEBUB HASAN SHIMUL · CYBER TEAM HELP**

## ফিচার
- ফ্লোটিং ওভারলে বাবল + প্যানেল (গেম/কলের উপরে), ড্র্যাগ করা যায়, নোটিফিকেশনে Stop
- ৩-কলাম সাউন্ড গ্রিড, ক্যাটাগরি, সার্চ, পছন্দ (লং-প্রেস)
- বিল্ট-ইন বাংলা/English ফ্রেজ (ডিভাইস TTS), Pitch/Speed, ইফেক্ট: Normal/Robot/Deep/Bright
- নিজের mp3/wav/ogg ক্লিপ ইমপোর্ট, ভলিউম, Stop, Loop
- কাস্টম প্যাক `.sfvoice` এক্সপোর্ট/ইমপোর্ট
- My Voice গেট টগল + Root সনাক্তকরণ তথ্য পেজ

## সৎ সীমা
নন-রুট Android-এ অন্য অ্যাপ/কলের মাইক লাইনে সরাসরি অডিও ঢোকানো যায় না। সাউন্ড স্পিকার/মিডিয়া দিয়ে বাজে, কাছের মাইক ধরতে পারে। ফলাফল ROM, অডিও HAL, নেটওয়ার্ক ও ক্যারিয়ার অনুযায়ী বদলাতে পারে। অন্যের কল রেকর্ড করা হয় না, অডিও HAL বদলানো হয় না।

## বিল্ড
GitHub Actions: `docs/github-actions-build.yml` ফাইলটা `.github/workflows/build.yml` হিসেবে পেস্ট করলেই APK বিল্ড + Release হবে।
লোকাল: `gradle assembleDebug` (JDK 17, Android SDK 34)

Package: `com.cyberteamhelp.shadowffvoice` · Version 1.0.0
