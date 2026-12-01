# সার্ভার চালু করার গাইড (HTTPS, প্রোডাকশন)

> **ফ্রিতে চালাতে চান?** Google Cloud: [GOOGLE_CLOUD_SETUP.md](GOOGLE_CLOUD_SETUP.md) • Oracle Cloud: [ORACLE_SETUP.md](ORACLE_SETUP.md)

এই গাইড মেনে একটি Linux সার্ভারে Attendants চালু করলে:
- `https://আপনার-ডোমেইন` দিয়ে সব ফোন সিঙ্ক করবে (HTTPS সার্টিফিকেট Caddy নিজে নেয় ও নবায়ন করে)
- প্রতিদিন স্বয়ংক্রিয় ব্যাকআপ হবে
- ভুল PIN দিয়ে বারবার চেষ্টা করলে অ্যাকাউন্ট সাময়িক লক হবে

---

## ১. যা লাগবে

| জিনিস | বিবরণ |
|---|---|
| Linux সার্ভার (VPS) | Ubuntu 22.04/24.04, কমপক্ষে 1 GB RAM (মুখ মেলানোর জন্য 2 GB ভালো), x86-64 বা ARM64 |
| ডোমেইন | যেমন `attendance.yourcompany.com` |
| DNS | ডোমেইনের **A record** → সার্ভারের পাবলিক IP |
| এই কম্পিউটার | প্যাকেজ বানাতে (JDK 21 আগে থেকেই আছে) |

DNS সেট করার পর কয়েক মিনিট থেকে কয়েক ঘণ্টা লাগতে পারে। যাচাই: `ping attendance.yourcompany.com` সার্ভারের IP দেখালে ঠিক আছে।

---

## ২. এই কম্পিউটারে প্যাকেজ বানানো

প্রজেক্ট ফোল্ডারে PowerShell খুলে:

```powershell
$env:JAVA_HOME = "C:\Program Files\Eclipse Adoptium\jdk-21.0.13.9-hotspot"
powershell -ExecutionPolicy Bypass -File deploy\package.ps1
```

তৈরি হবে: `build\attendants-deploy.tar.gz` (~১৬ MB)

---

## ৩. সার্ভারে পাঠানো

```powershell
scp build\attendants-deploy.tar.gz root@SERVER_IP:/root/
```

---

## ৪. সার্ভারে Docker ইনস্টল ও চালু করা

সার্ভারে লগইন করে (`ssh root@SERVER_IP`):

```bash
curl -fsSL https://get.docker.com | sh
mkdir -p /opt/attendants && cd /opt/attendants
tar -xzf /root/attendants-deploy.tar.gz
cp .env.example .env
nano .env
```

`.env`-এ অবশ্যই পূরণ করুন:

| ঘর | উদাহরণ | মানে |
|---|---|---|
| `DOMAIN` | `attendance.yourcompany.com` | আপনার ডোমেইন |
| `ACME_EMAIL` | `it@yourcompany.com` | সার্টিফিকেট নোটিশের ইমেইল |
| `TZ` | `Asia/Dhaka` বা `Asia/Riyadh` | কোম্পানির টাইম জোন |
| `COMPANY_NAME` | `Your Company Ltd` | কোম্পানির নাম |
| `ADMIN_CODE` | `ADMIN` | মালিকের লগইন কোড |
| `ADMIN_PIN` | ৪-৮ অঙ্ক | মালিকের PIN (একই অঙ্ক বারবার নয়) |
| `CURRENCY`, `WEEKLY_OFF` | `BDT`, `FRI` | মুদ্রা ও সাপ্তাহিক ছুটি |

তারপর চালু করুন:

```bash
ufw allow 80 && ufw allow 443        # firewall চালু থাকলে
docker compose up -d --build
docker compose logs -f server         # "Created company ..." দেখলে Ctrl+C
```

ব্রাউজারে খুলুন: `https://attendance.yourcompany.com/health` → `{"status":"ok"}` দেখালে সব ঠিক।

**প্রথমবার চালুর পর `.env` থেকে `ADMIN_PIN` মুছে দিন** (আর দরকার নেই)।

> নিরাপত্তা: `ADMIN_PIN` না দিলে সার্ভার চালুই হবে না — ডেমো কোম্পানি (যার PIN সবাই জানে) প্রোডাকশনে কখনো তৈরি হয় না।

---

## ৫. অ্যাপ থেকে যুক্ত হওয়া

লগইন স্ক্রিনের **Server** ঘরে: `https://attendance.yourcompany.com`
তারপর `ADMIN` + PIN দিয়ে লগইন → **টিম** ট্যাব থেকে ব্রাঞ্চের লোকেশন, শিফট ও কর্মী (একজন করে বা CSV দিয়ে) যোগ করুন।

ইন্টারনেটের সার্ভারের জন্য অ্যাপ শুধু `https://` গ্রহণ করে। `http://` শুধু লোকাল নেটওয়ার্কে টেস্টের জন্য।

**কোম্পানি খোলা (প্রথমবার):** `.env`-এ `ADMIN_PIN` খালি রাখলে সার্ভার কোম্পানি ছাড়াই চালু হয় আর লগে একটা
**SETUP CODE** দেখায় (`sudo docker compose logs server | grep "SETUP CODE"`)। অ্যাপে **ম্যানেজমেন্ট → নতুন কোম্পানি খুলুন**
→ সার্ভারের ঠিকানা ও এই কোড দিন। কোড ছাড়া কেউ আপনার সার্ভারে কোম্পানি খুলতে পারবে না, আর একবার খোলা হলে আর খোলা যায় না।

**মুখের ছবি (জরুরি):** সার্ভার প্রতিটি হাজিরার লাইভ ছবি এইচআরের দেওয়া ছবির সাথে মেলায়। তাই প্রত্যেক কর্মীর জন্য
**টিম → কর্মী → "ছবি তুলুন"** (বা "গ্যালারি থেকে") দিয়ে একবার মুখের ছবি দিন — ছবি না থাকলে সেই কর্মী হাজিরা দিতে পারবেন না।
হোম পাতায় "মুখের ছবি নেই এমন কর্মী" সংখ্যা দেখায়। সার্ভার চালুর লগে `Face matching ON` লেখা থাকলে মেলানো চালু আছে
(`docker compose logs server | grep -i face`)।

---

## ৬. ব্যাকআপ ও রিস্টোর

- সার্ভার প্রতিদিন `/opt/attendants/data/backups/` এ কপি রাখে (শেষ ১৪টি; `BACKUP_KEEP` দিয়ে বদলানো যায়)।
- **সার্ভারের বাইরেও কপি রাখুন** (সার্ভার নষ্ট হলে যেন ডাটা থাকে)। এই কম্পিউটার থেকে সপ্তাহে একবার:
  ```powershell
  scp -r root@SERVER_IP:/opt/attendants/data/backups .\attendants-backups
  ```
- রিস্টোর:
  ```bash
  cd /opt/attendants && docker compose stop server
  cp data/backups/attendants-state-YYYYMMDD-HHMM.json data/attendants-state.json
  docker compose start server
  ```

---

## ৭. রিলিজ APK (কর্মীদের ফোনে দেওয়ার জন্য)

প্রজেক্ট ফোল্ডারে PowerShell খুলে একটাই কমান্ড:

```powershell
powershell -ExecutionPolicy Bypass -File deploy\make-release.ps1
```

- **প্রথমবার** একটা পাসওয়ার্ড ও কোম্পানির নাম চাইবে, তারপর সাইনিং কী (`release-key.jks`) বানাবে।
  ⚠️ `release-key.jks` ফাইল আর পাসওয়ার্ড **ব্যাকআপ রাখুন** (Google Drive + কাগজে লিখে)। হারালে কর্মীদের ফোনে
  আর কখনো আপডেট দেওয়া যাবে না — সবাইকে অ্যাপ মুছে নতুন করে ইনস্টল করতে হবে।
- শেষে তৈরি হবে **`build\Attendants.apk`** — এই ফাইলটাই কর্মীদের দিন (WhatsApp / Google Drive লিংক)।
- পরের বার থেকে একই কমান্ড চালালে শুধু নতুন APK বানায় (একই কী দিয়ে, তাই আপডেট হিসেবে ইনস্টল হয়)।
- `keystore.properties` ও `release-key.jks` GitHub-এ যায় না।

রিলিজ APK প্লেইন `http://` দিয়ে কোনো সার্ভারে যুক্ত হয় না — শুধু HTTPS।

---

## ৮. আপডেট দেওয়া

নতুন কোড হলে ধাপ ২–৩ আবার করুন, তারপর সার্ভারে:

```bash
cd /opt/attendants
tar -xzf /root/attendants-deploy.tar.gz --exclude=.env.example
docker compose up -d --build
```

`data/` ফোল্ডার ও `.env` অক্ষত থাকে।

---

## ৯. সার্ভারের নিরাপত্তা ব্যবস্থা

| ব্যবস্থা | বিবরণ |
|---|---|
| HTTPS | Caddy স্বয়ংক্রিয় সার্টিফিকেট, HSTS হেডার; শুধু `/api/*` ও `/health` খোলা |
| PIN হ্যাশ | PBKDF2 (১,২০,০০০ রাউন্ড); সার্ভারেও আসল PIN সংরক্ষিত নয় |
| ভুল PIN লক | একটি অ্যাকাউন্টে ৫ বার ভুল → ১৫ মিনিট লক, পরের বার ৩০, ৬০… (সর্বোচ্চ ২৪ ঘণ্টা); একই IP থেকে ১৫ মিনিটে ৩০ বার ভুল → ব্লক |
| সেশন | টোকেন শুধু হ্যাশ হিসেবে জমা; ৩০ দিন সিঙ্ক না করলে আবার লগইন (`SESSION_IDLE_DAYS`); ১৮০ দিনে বাধ্যতামূলক নতুন লগইন |
| অটো লগআউট | ডিভাইস রিসেট, PIN বদল বা অ্যাকাউন্ট নিষ্ক্রিয় করলে ওই কর্মীর অন্য ফোনগুলো সাথে সাথে লগআউট |
| ডিভাইস লক | এক অ্যাকাউন্ট এক ফোন |
| রিকোয়েস্ট সীমা | একটি রিকোয়েস্ট সর্বোচ্চ ৫ MB / ২০০টি পরিবর্তন |
| মুখ মেলানো | প্রতিটি হাজিরার ছবি সার্ভারে এইচআরের ছবির সাথে মেলানো (OpenCV YuNet + SFace, মডেল ফাইল `server/models` থেকে প্যাকেজের সাথে যায়); না মিললে হাজিরা বাতিল ও অডিট লগে সতর্কতা। কড়াকড়ি: `.env`-এ `FACE_MATCH_THRESHOLD` (বেশি = কড়া) |

মনে রাখবেন: কেউ ইচ্ছে করে কারো কোডে ৫ বার ভুল PIN দিলে সেই কর্মী ১৫ মিনিট লগইন করতে পারবে না — এটা অনুমান করে PIN ভাঙা ঠেকানোর মূল্য।
