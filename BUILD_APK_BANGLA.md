# JAIDI MUSIC v12.0 — GitHub থেকে APK বানানোর সহজ গাইড

**Package:** `com.jaidimusic.app`  
**Version:** `12.0` (`versionCode 13`)  
**Author:** `ABU TALHA JAIDI OS`

## v12.0 নতুন আপডেট
1. **Settings → Theme** (কালার-অনলি থিম সিলেক্টর):
   - **Default** (ডিফল্ট): Dark Navy (`#0B1026`) ও Cyan (`#00D2FF`) — ১০০% আগের মতোই।
   - **Extra Black** (AMOLED): `#000000` ব্যাকগ্রাউন্ড/নেভ/মিনি-প্লেয়ার ও `#111111` কার্ড।
   - **White** (Light Mode): `#FFFFFF` ব্যাকগ্রাউন্ড, `#F2F4F8` কার্ড/বার ও `#111827` টেক্সট।
   - থিম সিলেক্ট করলে Android স্ট্যাটাস বার, নেভিগেশন বার ও WebView ব্যাকগ্রাউন্ড সাথে সাথে আপডেট হয় এবং `SharedPreferences`-এ সেভ থাকে।
2. **Realistic Welding Arc & Sparks Seekbar**:
   - **Welding Spark** স্টাইলে থাম্ব পজিশনে সাদা-নীল আর্ক ফ্ল্যাশ ও ১০–১৪টি উড়ন্ত সোনালি-কমলা স্পার্ক।
   - গান পজ করলে স্পার্ক ধীরে নিভে হালকা জ্বলন্ত এম্বার থাকে।
   - **Waveform**, **Classic**, **Welding Spark** — তিনটি সিকবারই থিম অনুযায়ী রঙ পরিবর্তন করে।

## GitHub থেকে অটো APK বানানোর নিয়ম
1. GitHub-এ নতুন একটি রিপোজিটরি (যেমন: `jaidi-music`) তৈরি করুন।
2. ডাউনলোড করা ZIP ফাইলটি এক্সট্রাক্ট করে ভেতরের **সব ফাইল ও ফোল্ডার** (`.github/workflows/build-apk.yml` সহ) রিপোজিটরিতে আপলোড করুন।
3. GitHub রিপোজিটরির **Actions** ট্যাবে যান।
4. **Build JAIDI MUSIC APK** ওয়ার্কফ্লো চালু হবে (না হলে **Run workflow** চাপুন)।
5. বিল্ড শেষ হলে নিচে **Artifacts** সেকশন থেকে **`JAIDI-MUSIC-v12.0-debug-apk`** ডাউনলোড করে আনজিপ করলেই আপনার `.apk` পেয়ে যাবেন।

*নোট: এই প্রজেক্টে JDK 17, Gradle 8.7 এবং AGP 8.5.2 আগে থেকেই কনফিগার করা আছে।*
