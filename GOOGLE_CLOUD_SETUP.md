# ফ্রি সার্ভার চালু করার গাইড — Google Cloud (e2-micro, Free Tier)

লক্ষ্য: `https://attendance.9starbd.com` ঠিকানায় হাজিরা সার্ভার চালু করা, Google-এর ফ্রি সার্ভারে।
মোট সময়: প্রায় ১ ঘণ্টা। ধাপগুলো ক্রমানুসারে করুন। এই গাইডে SSH কী বা কমান্ড দিয়ে ফাইল পাঠানো লাগে না —
সব ব্রাউজার থেকেই হয়।

**আগে জেনে রাখুন:**
- কার্ড (ডেবিট/ক্রেডিট) লাগবে — যাচাইয়ের জন্য। নতুন অ্যাকাউন্টে ৯০ দিনের জন্য $300 ক্রেডিটও দেয়।
- ফ্রি শুধু **একটা e2-micro সার্ভার**, শুধু **আমেরিকার ৩টি অঞ্চলে** (us-west1, us-central1, us-east1),
  **৩০ GB Standard ডিস্ক**। এর বাইরে কিছু নিলে টাকা কাটবে — তাই নিচের সেটিং হুবহু মানুন।
- সার্ভার ছোট (১ GB RAM)। শ'খানেক কর্মীর জন্য যথেষ্ট; সেটআপ স্ক্রিপ্ট নিজে ২ GB swap যোগ করে।
- বাইরে যাওয়া ডাটার (ইন্টারনেট ট্রাফিক) ফ্রি সীমা কম — তাই ধাপ ৭-এর **বাজেট অ্যালার্ট** অবশ্যই দিন,
  খরচ শুরু হলেই ইমেইল আসবে।

> ধাপ ১–৪ আপনাকে নিজে করতে হবে (অ্যাকাউন্ট, কার্ড, ডোমেইন)। কোথাও আটকে গেলে স্ক্রিনশট বা
> স্ক্রিনের লেখা Claude-কে দিন।

---

## ধাপ ১ — Google Cloud অ্যাকাউন্ট

1. <https://console.cloud.google.com> খুলুন, আপনার Gmail দিয়ে লগইন।
2. উপরে **"Start free"** / **"Activate"** বাটন → দেশ Bangladesh → কার্ড দিন → শেষ করুন।
3. উপরের প্রজেক্ট বাছাইয়ের জায়গা → **New Project** → নাম `attendants` → **Create** → সেটি বাছাই করুন।

## ধাপ ২ — সার্ভার (VM) তৈরি

1. উপরের সার্চ বক্সে লিখুন **Compute Engine** → খুলুন। প্রথমবার **Enable** চাইলে চাপুন (১–২ মিনিট)।
2. **VM instances → Create instance**।
3. সেটিং — **হুবহু এগুলো** দিন:

| ঘর | কী দেবেন |
|---|---|
| Name | `attendants` |
| Region | **us-central1 (Iowa)** (অথবা us-west1 / us-east1 — অন্য কোনোটা না) |
| Machine type | **E2 → e2-micro** (পাশে free tier লেখা থাকতে পারে) |
| Boot disk → **Change** | Operating system: **Ubuntu**, Version: **Ubuntu 24.04 LTS (x86/64)**, Boot disk type: **Standard persistent disk** ⚠️ (Balanced না), Size: **30 GB** |
| Firewall (Networking অংশে) | ✅ **Allow HTTP traffic**  ✅ **Allow HTTPS traffic** |

4. ডানদিকে মাসিক খরচের আনুমানিক হিসাব দেখায় — সেখানে free tier ছাড় দেখানোর কথা।
5. **Create** চাপুন। ১ মিনিটে সবুজ ✓ আসবে।

## ধাপ ৩ — স্থায়ী IP (যাতে পরে না বদলায়)

1. সার্চ বক্সে **IP addresses** (VPC network) → খুলুন।
2. `attendants`-এর **External IP**-র সারির ⋮ মেনু → **Promote to static IP address** → নাম `attendants-ip` → Reserve।
3. IP-টা কপি করে রাখুন (যেমন `34.xx.xx.xx`)।

## ধাপ ৪ — সাবডোমেইন সার্ভারে লাগানো

`9starbd.com`-এর DNS যেখানে (cPanel / Namecheap / Cloudflare ইত্যাদি) সেখানে:

| Type | Host / Name | Value | TTL |
|---|---|---|---|
| **A** | `attendance` | ধাপ ৩-এর IP | Auto / 300 |

যাচাই (এই কম্পিউটারের PowerShell-এ) — IP দেখালে ঠিক আছে:

```powershell
nslookup attendance.9starbd.com
```

> Cloudflare হলে রেকর্ডের কমলা মেঘটা **ধূসর (DNS only)** করুন।

## ধাপ ৫ — প্যাকেজ বানানো (এই কম্পিউটারে)

প্রজেক্ট ফোল্ডারে (`C:\Users\user\Downloads\attendants`) PowerShell খুলে:

```powershell
powershell -ExecutionPolicy Bypass -File deploy\package.ps1
```

`Created ...\build\attendants-deploy.tar.gz` এলে তৈরি।

## ধাপ ৬ — ফাইল সার্ভারে পাঠানো ও সেটআপ (ব্রাউজার থেকে)

1. **VM instances** পাতায় `attendants`-এর পাশে **SSH** বাটন চাপুন → নতুন উইন্ডোতে কালো টার্মিনাল খুলবে
   (Authorize চাইলে Authorize)।
2. টার্মিনালের উপরে **UPLOAD FILE** (⬆) → এই দুটো ফাইল বাছাই করুন (একটা একটা করে হলেও চলবে):
   - `C:\Users\user\Downloads\attendants\build\attendants-deploy.tar.gz` (১৬০ MB, কয়েক মিনিট লাগবে)
   - `C:\Users\user\Downloads\attendants\deploy\server-setup.sh`
3. আপলোড শেষ হলে টার্মিনালে লিখুন:

```bash
bash server-setup.sh
```

4. শেষে সেটিংস ফাইল খুলুন:

```bash
nano ~/attendants/.env
```

এই লাইনগুলো পূরণ করুন:

```
DOMAIN=attendance.9starbd.com
ACME_EMAIL=আপনার-ইমেইল
TZ=Asia/Dhaka
COMPANY_NAME=আপনার কোম্পানির নাম
ADMIN_CODE=ADMIN
ADMIN_NAME=আপনার নাম
ADMIN_PIN=৪-৮ অঙ্কের PIN (ইংরেজি অঙ্কে, যেমন 482913)
CURRENCY=BDT
WEEKLY_OFF=FRI
BRANCH_NAME=Head Office
```

সেভ: `Ctrl+O` → `Enter` → বের হতে `Ctrl+X`। তারপর চালু করুন:

```bash
cd ~/attendants && sudo docker compose up -d --build
```

## ধাপ ৭ — বাজেট অ্যালার্ট (জরুরি, ২ মিনিট)

সার্চ বক্সে **Budgets & alerts** → **Create budget** → Amount: **$1** → alert 50%, 100% → Finish।
কোনো খরচ শুরু হলেই ইমেইল পাবেন, তখন Claude-কে জানাবেন।

## ধাপ ৮ — যাচাই

SSH টার্মিনালে:

```bash
sudo docker compose logs server | grep -iE "face|company|attendants"
```

- `Face matching ON` — মুখ মেলানো চালু ✅
- `Created company '...'` — আপনার কোম্পানি তৈরি ✅

ব্রাউজারে <https://attendance.9starbd.com/health> → `{"status":"ok"}` দেখালে সার্ভার তৈরি 🎉
(প্রথমবার HTTPS সার্টিফিকেট আসতে ১–২ মিনিট লাগতে পারে।)

প্রথম চালুর পর `.env` থেকে `ADMIN_PIN=`-এর PIN মুছে দিন (আর লাগবে না)।

## ধাপ ৯ — অ্যাপ থেকে যুক্ত হওয়া

লগইন স্ক্রিনের Server ঘরে `https://attendance.9starbd.com` → `ADMIN` + PIN।
তারপর হোম পাতার গাইড: ব্রাঞ্চের লোকেশন → শিফট → কর্মী → **প্রত্যেক কর্মীর মুখের ছবি**।

---

## পরে যা কাজে লাগবে

- **আপডেট দেওয়া** (ডাটা থাকে): ধাপ ৫ আবার → SSH-এ নতুন `attendants-deploy.tar.gz` আপলোড →
  `bash server-setup.sh && cd ~/attendants && sudo docker compose up -d --build`
- **ব্যাকআপ নামানো:** SSH টার্মিনালে `tar -czf ~/backup.tar.gz -C ~/attendants data` → উপরের
  **DOWNLOAD FILE** → `/home/<আপনার-নাম>/backup.tar.gz`। মাসে অন্তত একবার।
- **৯০ দিন পর:** ফ্রি ট্রায়াল শেষে Google "Upgrade" করতে বলে। আপগ্রেড করলেও e2-micro ফ্রি সীমার মধ্যে থাকলে
  বিল আসে না (বাজেট অ্যালার্ট রাখুন)। আপগ্রেড না করলে সার্ভার বন্ধ হয়ে যাবে — তার আগে ব্যাকআপ নিন।

| সমস্যা | কমান্ড (SSH-এ) |
|---|---|
| সার্ভার চলছে কিনা | `cd ~/attendants && sudo docker compose ps` |
| সার্ভারের লগ | `sudo docker compose logs --tail 100 server` |
| HTTPS আসছে না | `sudo docker compose logs --tail 100 caddy` (সাধারণত DNS এখনো ঠিক হয়নি, বা ধাপ ২-এর HTTP/HTTPS টিক দেওয়া হয়নি) |
| রিস্টার্ট | `sudo docker compose restart` |
