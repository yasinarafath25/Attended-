# ফ্রি সার্ভার চালু করার গাইড — Oracle Cloud "Always Free"

লক্ষ্য: `https://attendance.9starbd.com` ঠিকানায় হাজিরা সার্ভার চালু করা, মাসিক কোনো খরচ ছাড়া।
মোট সময়: প্রায় ১–২ ঘণ্টা। ধাপগুলো ক্রমানুসারে করুন।

> ধাপ ১–৪ আপনাকে নিজে করতে হবে (অ্যাকাউন্ট, কার্ড, ডোমেইন)। ধাপ ৫ থেকে কোথাও আটকে গেলে
> স্ক্রিনে যা লেখা আসছে সেটা কপি করে Claude-কে দিন।

---

## ধাপ ১ — Oracle অ্যাকাউন্ট খোলা

1. <https://www.oracle.com/cloud/free/> → **Start for free**।
2. নাম, ইমেইল, দেশ (Bangladesh) দিন।
3. **Home Region** বাছাই: কাছের একটা নিন — যেমন **India South (Hyderabad)**, **India West (Mumbai)** বা **Singapore**।
   ⚠️ এটা পরে আর বদলানো যায় না।
4. কার্ড যাচাই: ডেবিট/ক্রেডিট কার্ড দিন। Oracle সাময়িকভাবে ছোট একটা অঙ্ক আটকে রেখে ফেরত দেয়।
   Always Free জিনিসের মধ্যে থাকলে বিল আসে না।
5. অ্যাকাউন্ট চালু হতে কয়েক মিনিট লাগতে পারে (ইমেইল আসবে)।

## ধাপ ২ — সার্ভার (Instance) তৈরি

1. Oracle Console → ☰ মেনু → **Compute → Instances → Create instance**।
2. **Name:** `attendants`
3. **Image and shape → Edit:**
   - Image: **Canonical Ubuntu 24.04**
   - Shape: **Ampere → VM.Standard.A1.Flex**, OCPU = **2**, Memory = **12 GB**
     (পাশে "Always Free-eligible" লেখা থাকবে)
4. **Add SSH keys:** "Generate a key pair for me" → **Save private key** চাপুন।
   ফাইলটা রাখুন এখানে: `C:\Users\user\.ssh\oracle.key` (ফোল্ডার না থাকলে বানান)। ⚠️ এই ফাইল হারাবেন না।
5. **Create** চাপুন। ১–২ মিনিটে স্ট্যাটাস **Running** হবে।
6. Instance পাতায় **Public IP address** কপি করে রাখুন (যেমন `140.238.xx.xx`)।

**"Out of capacity" এলে:** কয়েক ঘণ্টা পরে আবার চেষ্টা করুন, বা Create পাতায় অন্য
"Availability domain" বাছাই করুন। একদমই না পেলে Shape-এ **AMD → VM.Standard.E2.1.Micro** নিন
(ছোট, ১ GB RAM — চলবে, সেটআপ স্ক্রিপ্ট নিজে থেকে ২ GB swap যোগ করবে)।

## ধাপ ৩ — Oracle-এর ফায়ারওয়ালে 80 ও 443 খোলা

1. Instance পাতায় **Primary VNIC → Subnet** লিংকে ক্লিক → **Security Lists** → **Default Security List**।
2. **Add Ingress Rules**:
   - Source CIDR: `0.0.0.0/0` • IP Protocol: **TCP** • Destination Port Range: `80,443`
3. **Add Ingress Rules** আবার (ঐচ্ছিক, দ্রুত HTTPS-এর জন্য):
   - Source CIDR: `0.0.0.0/0` • IP Protocol: **UDP** • Destination Port Range: `443`

## ধাপ ৪ — সাবডোমেইন সার্ভারে লাগানো

`9starbd.com` যেখান থেকে কিনেছেন (বা যেখানে DNS আছে — cPanel / Namecheap / Cloudflare ইত্যাদি) সেখানে:

| Type | Host / Name | Value | TTL |
|---|---|---|---|
| **A** | `attendance` | ধাপ ২-এর Public IP | Auto / 300 |

যাচাই (এই কম্পিউটারের PowerShell-এ), IP দেখালে ঠিক আছে (কয়েক মিনিট থেকে কয়েক ঘণ্টা লাগতে পারে):

```powershell
nslookup attendance.9starbd.com
```

> Cloudflare ব্যবহার করলে রেকর্ডের পাশের কমলা মেঘটা **ধূসর (DNS only)** করে দিন।

## ধাপ ৫ — প্যাকেজ বানানো ও সার্ভারে পাঠানো (এই কম্পিউটার থেকে)

প্রজেক্ট ফোল্ডারে PowerShell খুলুন (`C:\Users\user\Downloads\attendants`):

```powershell
powershell -ExecutionPolicy Bypass -File deploy\package.ps1
```

`Created ...\build\attendants-deploy.tar.gz` লিখলে প্যাকেজ তৈরি। এবার কী-ফাইলের অনুমতি ঠিক করুন (একবারই লাগে,
না করলে Windows-এর ssh কী-টা ব্যবহার করতে দেয় না):

```powershell
icacls $env:USERPROFILE\.ssh\oracle.key /inheritance:r /grant:r "$($env:USERNAME):R"
```

তারপর দুটো ফাইল সার্ভারে পাঠান (`IP` জায়গায় আপনার Public IP):

```powershell
scp -i $env:USERPROFILE\.ssh\oracle.key build\attendants-deploy.tar.gz deploy\server-setup.sh ubuntu@IP:~
```

প্রথমবার "Are you sure you want to continue connecting" জিজ্ঞেস করলে `yes` লিখুন।

## ধাপ ৬ — সার্ভারে সেটআপ চালানো

সার্ভারে ঢুকুন:

```powershell
ssh -i $env:USERPROFILE\.ssh\oracle.key ubuntu@IP
```

এখন আপনি সার্ভারের ভিতরে (`ubuntu@attendants:~$` দেখাবে)। চালান:

```bash
bash server-setup.sh
```

এটা Docker ইনস্টল করে, ফায়ারওয়াল খোলে, অ্যাপ খুলে রাখে। শেষে সেটিংস ফাইল খুলতে বলবে:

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
ADMIN_PIN=৪-৮ অঙ্কের একটা PIN (ইংরেজি অঙ্কে, যেমন 482913)
CURRENCY=BDT
WEEKLY_OFF=FRI
BRANCH_NAME=Head Office
```

সেভ: `Ctrl+O` → `Enter` → বের হতে `Ctrl+X`। এবার চালু করুন:

```bash
cd ~/attendants && sudo docker compose up -d --build
```

## ধাপ ৭ — যাচাই

```bash
sudo docker compose logs server | grep -iE "face|company|attendants"
```

এগুলো দেখা গেলে সব ঠিক:
- `Face matching ON` — মুখ মেলানো চালু ✅
- `Created company '...'` — আপনার খালি কোম্পানি তৈরি ✅

ফোন বা কম্পিউটারের ব্রাউজারে খুলুন: <https://attendance.9starbd.com/health> → `{"status":"ok"}` দেখালে HTTPS-সহ সার্ভার তৈরি 🎉

প্রথম চালুর পর নিরাপত্তার জন্য `.env` থেকে `ADMIN_PIN=` লাইনের PIN মুছে দিন (কোম্পানি তৈরি হয়ে গেছে, আর লাগবে না)।

## ধাপ ৮ — অ্যাপ থেকে যুক্ত হওয়া

লগইন স্ক্রিনের Server ঘরে: `https://attendance.9starbd.com` → `ADMIN` + আপনার PIN।
তারপর হোম পাতার গাইড ধরে: ব্রাঞ্চের লোকেশন → শিফট → কর্মী → **প্রত্যেক কর্মীর মুখের ছবি**।

---

## পরে যা কাজে লাগবে

**নতুন আপডেট সার্ভারে দেওয়া** (ডাটা থাকে, শুধু প্রোগ্রাম বদলায়): ধাপ ৫ আবার করুন, তারপর সার্ভারে:

```bash
bash server-setup.sh && cd ~/attendants && sudo docker compose up -d --build
```

**ব্যাকআপ নিজের কম্পিউটারে আনা** (মাসে অন্তত একবার; এই কম্পিউটারের PowerShell-এ):

```powershell
scp -i $env:USERPROFILE\.ssh\oracle.key -r ubuntu@IP:~/attendants/data .\server-backup
```

**সতর্কতা — অলস সার্ভার:** Oracle-এর ফ্রি অ্যাকাউন্টে কোনো সার্ভার অনেক দিন প্রায় একদম অলস থাকলে Oracle সেটা
বন্ধ করে দিতে পারে। নিয়মিত হাজিরা চললে সাধারণত সমস্যা হয় না; তবু ব্যাকআপ নিয়মিত রাখুন।

**সমস্যা হলে দেখার কমান্ড:**

| সমস্যা | কমান্ড (সার্ভারে) |
|---|---|
| সার্ভার চলছে কিনা | `cd ~/attendants && sudo docker compose ps` |
| সার্ভারের লগ | `sudo docker compose logs --tail 100 server` |
| HTTPS সার্টিফিকেট আসছে না | `sudo docker compose logs --tail 100 caddy` (সাধারণত DNS ঠিক হয়নি, বা ধাপ ৩-এর পোর্ট খোলা হয়নি) |
| রিস্টার্ট | `sudo docker compose restart` |
