<?php

namespace Database\Seeders;

use App\Models\Food;
use App\Models\User;
use Illuminate\Database\Seeder;

class FoodSeeder extends Seeder
{
    public function run(): void
    {
        $admin = User::where('is_admin', true)->first();

        // Format: [category, name, calories, protein_g, carbs_g, fat_g, fiber_g, serving_size_ml, description]
        $foods = [];

        // === MAKANAN POKOK (Indonesian Staples) ===
        $foods[] = ['makanan_pokok', 'Nasi Putih', 130, 2.7, 28.0, 0.3, 0.4, 100, 'Nasi putih matang per 100g'];
        $foods[] = ['makanan_pokok', 'Nasi Merah', 111, 2.6, 23.0, 0.9, 1.8, 100, 'Nasi merah matang per 100g'];
        $foods[] = ['makanan_pokok', 'Nasi Ketan', 173, 3.2, 37.0, 0.6, 0.5, 100, 'Ketan putih matang per 100g'];
        $foods[] = ['makanan_pokok', 'Nasi Uduk', 145, 3.0, 29.0, 2.0, 0.6, 100, 'Nasi uduk dengan santan per 100g'];
        $foods[] = ['makanan_pokok', 'Nasi Kuning', 148, 3.1, 28.0, 2.5, 0.5, 100, 'Nasi kuning dengan kunyit per 100g'];
        $foods[] = ['makanan_pokok', 'Mie Instan Rebus', 188, 4.5, 27.0, 7.0, 1.0, 100, 'Mie instan yang direbus tanpa bumbu'];
        $foods[] = ['makanan_pokok', 'Mie Ayam', 220, 8.0, 35.0, 5.0, 1.5, 150, 'Mie ayam dengan bakso dan sawi'];
        $foods[] = ['makanan_pokok', 'Mie Goreng', 240, 7.0, 38.0, 8.0, 2.0, 150, 'Mie goreng dengan kecap dan sayur'];
        $foods[] = ['makanan_pokok', 'Bihun Rebus', 105, 0.4, 25.0, 0.2, 0.3, 100, 'Bihun jagung matang'];
        $foods[] = ['makanan_pokok', 'Kwetiaw Rebus', 110, 3.0, 24.0, 1.0, 0.5, 100, 'Kwetiaw lebar matang'];
        $foods[] = ['makanan_pokok', 'Lontong', 130, 2.8, 28.0, 0.4, 0.4, 100, 'Lontong komas per 100g'];
        $foods[] = ['makanan_pokok', 'Ketupat', 140, 3.0, 30.0, 0.5, 0.5, 100, 'Ketupat komas per 100g'];
        $foods[] = ['makanan_pokok', 'Bubur Ayam', 160, 6.0, 25.0, 4.0, 1.0, 150, 'Bubur nasi dengan ayam suwir'];
        $foods[] = ['makanan_pokok', 'Bubur Sumsum', 120, 2.0, 25.0, 1.0, 0.5, 150, 'Bubur tepung beras dengan santan'];
        $foods[] = ['makanan_pokok', 'Jagung Rebus', 96, 3.4, 21.0, 1.5, 2.4, 100, 'Jagung manis rebus per 100g'];
        $foods[] = ['makanan_pokok', 'Singkong Rebus', 130, 1.5, 31.0, 0.3, 1.8, 100, 'Singkong rebus per 100g'];
        $foods[] = ['makanan_pokok', 'Ubi Jalar Rebus', 86, 1.6, 20.0, 0.1, 3.0, 100, 'Ubi jalar rebus per 100g'];
        $foods[] = ['makanan_pokok', 'Kentang Rebus', 77, 2.0, 18.0, 0.1, 2.2, 100, 'Kentang rebus per 100g'];
        $foods[] = ['makanan_pokok', 'Roti Tawar', 265, 9.0, 49.0, 3.2, 2.3, 100, 'Roti tawar per 100g'];
        $foods[] = ['makanan_pokok', 'Roti Gandum', 247, 13.0, 41.0, 3.0, 7.0, 100, 'Roti whole wheat per 100g'];
        $foods[] = ['makanan_pokok', 'Roti Boy', 290, 7.0, 48.0, 8.0, 1.5, 60, 'Roti boy per buah (60g)'];
        $foods[] = ['makanan_pokok', 'Kue Cucur', 220, 2.0, 45.0, 3.0, 1.0, 60, 'Kue cucur per buah'];
        $foods[] = ['makanan_pokok', 'Kue Dadar Gulung', 180, 3.0, 25.0, 6.0, 0.5, 50, 'Dadar gulung isi kelapa'];
        $foods[] = ['makanan_pokok', 'Serabi', 150, 3.0, 28.0, 2.0, 0.5, 50, 'Serabi tradisional per buah'];
        $foods[] = ['makanan_pokok', 'Martabak Manis', 320, 6.0, 45.0, 12.0, 1.0, 100, 'Martabak manis per 100g'];
        $foods[] = ['makanan_pokok', 'Martabak Telur', 280, 12.0, 35.0, 10.0, 1.0, 100, 'Martabak telur per 100g'];
        $foods[] = ['makanan_pokok', 'Gado-gado', 180, 6.0, 20.0, 8.0, 4.0, 150, 'Sayur rebus dengan bumbu kacang'];
        $foods[] = ['makanan_pokok', 'Ketoprak', 160, 5.0, 22.0, 6.0, 3.0, 150, 'Tahu, lontong, taoge bumbu kacang'];

        // === LAUK PAUK (Indonesian Mains) ===
        $foods[] = ['lauk_pauk', 'Ayam Goreng', 240, 25.0, 0.0, 14.0, 0.0, 100, 'Ayam goreng tepung per 100g'];
        $foods[] = ['lauk_pauk', 'Ayam Bakar', 210, 23.0, 2.0, 12.0, 0.5, 100, 'Ayam bakar kecap per 100g'];
        $foods[] = ['lauk_pauk', 'Ayam Kecap', 230, 22.0, 5.0, 13.0, 0.8, 100, 'Ayam masak kecap per 100g'];
        $foods[] = ['lauk_pauk', 'Ayam Goreng Kalasan', 220, 24.0, 3.0, 11.0, 0.5, 100, 'Ayam goreng khas Kalasan'];
        $foods[] = ['lauk_pauk', 'Ayam Goreng Penyet', 250, 25.0, 1.0, 15.0, 0.0, 100, 'Ayam geprek sambal'];
        $foods[] = ['lauk_pauk', 'Tahu Goreng', 150, 8.0, 6.0, 9.0, 1.0, 100, 'Tahu putih goreng per 100g'];
        $foods[] = ['lauk_pauk', 'Tahu Bacem', 180, 9.0, 12.0, 11.0, 1.5, 100, 'Tahu bacem manis per 100g'];
        $foods[] = ['lauk_pauk', 'Tahu Telur', 180, 12.0, 8.0, 11.0, 1.0, 150, 'Tahu dengan telur dan bumbu kacang'];
        $foods[] = ['lauk_pauk', 'Tempe Goreng', 190, 15.0, 10.0, 11.0, 3.0, 100, 'Tempe goreng per 100g'];
        $foods[] = ['lauk_pauk', 'Tempe Bacem', 210, 16.0, 15.0, 12.0, 3.5, 100, 'Tempe bacem manis per 100g'];
        $foods[] = ['lauk_pauk', 'Tempe Orek', 170, 14.0, 8.0, 9.0, 2.0, 100, 'Tempe orek kecap'];
        $foods[] = ['lauk_pauk', 'Ikan Goreng', 170, 20.0, 0.0, 9.0, 0.0, 100, 'Ikan goreng umum per 100g'];
        $foods[] = ['lauk_pauk', 'Ikan Bakar', 150, 22.0, 1.0, 6.0, 0.0, 100, 'Ikan bakar per 100g'];
        $foods[] = ['lauk_pauk', 'Ikan Lele Goreng', 200, 18.0, 2.0, 13.0, 0.5, 100, 'Lele goreng per 100g'];
        $foods[] = ['lauk_pauk', 'Gurame Bakar', 140, 20.0, 1.0, 5.0, 0.0, 100, 'Ikan gurame bakar'];
        $foods[] = ['lauk_pauk', 'Udang Goreng', 120, 20.0, 2.0, 3.0, 0.2, 100, 'Udang goreng per 100g'];
        $foods[] = ['lauk_pauk', 'Udang Bakar', 110, 21.0, 1.0, 2.0, 0.1, 100, 'Udang bakar per 100g'];
        $foods[] = ['lauk_pauk', 'Cumi Goreng', 130, 16.0, 3.0, 6.0, 0.0, 100, 'Cumi goreng tepung'];
        $foods[] = ['lauk_pauk', 'Telur Rebus', 155, 13.0, 1.1, 11.0, 0.0, 50, 'Telur ayam rebus per butir (50g)'];
        $foods[] = ['lauk_pauk', 'Telur Dadar', 190, 14.0, 2.0, 14.0, 0.0, 100, 'Telur dadar per 100g'];
        $foods[] = ['lauk_pauk', 'Telur Balado', 200, 13.0, 3.0, 14.0, 0.5, 100, 'Telur rebus sambal balado'];
        $foods[] = ['lauk_pauk', 'Daging Sapi Bakar', 250, 26.0, 0.0, 16.0, 0.0, 100, 'Daging sapi bakar per 100g'];
        $foods[] = ['lauk_pauk', 'Daging Sapi Rendang', 320, 25.0, 5.0, 22.0, 1.0, 100, 'Rendang daging per 100g'];
        $foods[] = ['lauk_pauk', 'Daging Sapi Lodeh', 180, 18.0, 8.0, 9.0, 2.0, 100, 'Daging sapi masak santan'];
        $foods[] = ['lauk_pauk', 'Ayam Pop', 190, 22.0, 1.0, 10.0, 0.5, 100, 'Ayam pop khas Minang'];
        $foods[] = ['lauk_pauk', 'Ayam Taliwang', 240, 24.0, 4.0, 14.0, 0.8, 100, 'Ayam taliwang pedas'];
        $foods[] = ['lauk_pauk', 'Pepes Ikan', 150, 18.0, 3.0, 7.0, 0.5, 100, 'Ikan pepes daun pisang'];
        $foods[] = ['lauk_pauk', 'Pepes Tahu', 140, 10.0, 6.0, 8.0, 1.0, 100, 'Tahu pepes daun pisang'];
        $foods[] = ['lauk_pauk', 'Sate Ayam', 220, 20.0, 5.0, 12.0, 1.0, 50, 'Sate ayam per tusuk (50g)'];
        $foods[] = ['lauk_pauk', 'Sate Kambing', 250, 18.0, 2.0, 18.0, 0.5, 50, 'Sate kambing per tusuk (50g)'];
        $foods[] = ['lauk_pauk', 'Sate Sapi', 240, 19.0, 3.0, 16.0, 0.5, 50, 'Sate sapi per tusuk (50g)'];
        $foods[] = ['lauk_pauk', 'Bakso', 120, 8.0, 10.0, 5.0, 0.5, 50, 'Bakso sapi per butir (50g)'];
        $foods[] = ['lauk_pauk', 'Siomay', 140, 6.0, 12.0, 7.0, 1.0, 50, 'Siomay per potong (50g)'];
        $foods[] = ['lauk_pauk', 'Pempek', 130, 5.0, 15.0, 5.0, 0.5, 50, 'Pempek per potong (50g)'];
        $foods[] = ['lauk_pauk', 'Kulit Ayam Krispi', 350, 15.0, 2.0, 30.0, 0.0, 100, 'Kulit ayam goreng tepung'];

        // === SAYUR (Indonesian Vegetables) ===
        $foods[] = ['sayur', 'Sayur Asem', 60, 2.0, 12.0, 1.0, 3.0, 150, 'Sayur asem dengan jagung, kacang, melinjo'];
        $foods[] = ['sayur', 'Sayur Lodeh', 90, 3.0, 10.0, 5.0, 4.0, 150, 'Sayur lodeh santan dengan labu siam'];
        $foods[] = ['sayur', 'Sayur Bayam Rebus', 40, 3.0, 6.0, 0.5, 2.0, 100, 'Bayam rebus per 100g'];
        $foods[] = ['sayur', 'Sayur Kale Rebus', 35, 2.0, 5.0, 0.3, 2.5, 100, 'Kale rebus per 100g'];
        $foods[] = ['sayur', 'Sayur Kangkung Rebus', 30, 2.5, 4.0, 0.4, 2.0, 100, 'Kangkung rebus per 100g'];
        $foods[] = ['sayur', 'Sayur Buncis Rebus', 45, 2.5, 8.0, 0.2, 3.5, 100, 'Buncis rebus per 100g'];
        $foods[] = ['sayur', 'Sayur Wortel Rebus', 40, 1.0, 9.0, 0.2, 2.8, 100, 'Wortel rebus per 100g'];
        $foods[] = ['sayur', 'Sayur Kol Rebus', 35, 1.5, 7.0, 0.2, 2.5, 100, 'Kol rebus per 100g'];
        $foods[] = ['sayur', 'Sayur Kubis Rebus', 32, 1.3, 6.0, 0.2, 2.2, 100, 'Kubis rebus per 100g'];
        $foods[] = ['sayur', 'Tumis Kacang Panjang', 80, 3.0, 8.0, 4.0, 4.0, 100, 'Kacang panjang tumis bawang'];
        $foods[] = ['sayur', 'Tumis Wortel', 70, 1.5, 10.0, 3.0, 3.0, 100, 'Wortel tumis bawang putih'];
        $foods[] = ['sayur', 'Tumis Buncis', 75, 2.0, 9.0, 3.0, 3.5, 100, 'Buncis tumis bawang'];
        $foods[] = ['sayur', 'Tumis Kangkung', 60, 2.0, 7.0, 3.0, 2.0, 100, 'Kangkung tumis belacan'];
        $foods[] = ['sayur', 'Brokoli Rebus', 55, 4.0, 7.0, 0.6, 3.0, 100, 'Brokoli rebus per 100g'];
        $foods[] = ['sayur', 'Kembang Kol Rebus', 40, 2.0, 6.0, 0.3, 2.0, 100, 'Kembang kol rebus per 100g'];
        $foods[] = ['sayur', 'Tahu Isi Sayur', 100, 3.0, 12.0, 4.0, 1.0, 50, 'Tahu isi sayur per potong'];
        $foods[] = ['sayur', 'Tempe Mendoan', 90, 2.5, 10.0, 4.0, 0.5, 50, 'Tempe mendoan per potong'];
        $foods[] = ['sayur', 'Singkong Keju', 150, 2.0, 25.0, 5.0, 2.0, 100, 'Singkong rebus dengan keju'];
        $foods[] = ['sayur', 'Pepes Sayur', 70, 3.0, 8.0, 3.0, 3.0, 100, 'Sayur pepes daun pisang'];
        $foods[] = ['sayur', 'Opor Ayam', 180, 12.0, 5.0, 12.0, 0.5, 100, 'Opor ayam santan kuning'];
        $foods[] = ['sayur', 'Sayur Sop', 70, 4.0, 10.0, 2.0, 2.0, 150, 'Sayur sop bakso dan sayuran'];
        $foods[] = ['sayur', 'Soto Ayam', 120, 8.0, 10.0, 5.0, 1.0, 200, 'Soto ayam dengan nasi dan taoge'];
        $foods[] = ['sayur', 'Rawon', 150, 10.0, 8.0, 9.0, 1.0, 150, 'Rawon daging khas Jawa Timur'];
        $foods[] = ['sayur', 'Sayur Nangka', 90, 2.0, 12.0, 4.0, 3.0, 150, 'Sayur nangka muda santan'];
        $foods[] = ['sayur', 'Sayur Papaya', 85, 1.0, 15.0, 2.0, 2.0, 150, 'Sayur papaya muda'];
        $foods[] = ['sayur', 'Sayur Labu Siam', 50, 1.5, 9.0, 1.0, 2.0, 100, 'Sayur labu siam rebus'];
        $foods[] = ['sayur', 'Sayur Melinjo', 60, 2.0, 10.0, 1.0, 3.0, 100, 'Sayur melinjo rebus'];
        $foods[] = ['sayur', 'Sayur Terong', 55, 1.5, 8.0, 2.0, 3.0, 100, 'Terong masak santan'];

        // === BUAH (Indonesian Fruits) ===
        $foods[] = ['buah', 'Pisang Ambon', 89, 1.1, 23.0, 0.3, 2.6, 100, 'Pisang ambon per 100g'];
        $foods[] = ['buah', 'Pisang Kepok', 95, 1.3, 24.0, 0.4, 2.0, 100, 'Pisang kepok per 100g'];
        $foods[] = ['buah', 'Pisang Mas', 85, 1.0, 21.0, 0.2, 2.5, 100, 'Pisang mas per 100g'];
        $foods[] = ['buah', 'Apel', 52, 0.3, 14.0, 0.2, 2.4, 100, 'Apel per 100g'];
        $foods[] = ['buah', 'Pepaya', 43, 0.5, 11.0, 0.3, 1.7, 100, 'Pepaya per 100g'];
        $foods[] = ['buah', 'Mangga', 60, 0.8, 15.0, 0.4, 1.6, 100, 'Mangga per 100g'];
        $foods[] = ['buah', 'Jeruk', 47, 0.9, 12.0, 0.1, 2.4, 100, 'Jeruk per 100g'];
        $foods[] = ['buah', 'Semangka', 30, 0.6, 8.0, 0.2, 0.4, 100, 'Semangka per 100g'];
        $foods[] = ['buah', 'Melon', 34, 0.8, 8.0, 0.2, 0.9, 100, 'Melon per 100g'];
        $foods[] = ['buah', 'Anggur', 69, 0.7, 18.0, 0.2, 0.9, 100, 'Anggur per 100g'];
        $foods[] = ['buah', 'Nanas', 50, 0.5, 13.0, 0.1, 1.4, 100, 'Nanas per 100g'];
        $foods[] = ['buah', 'Durian', 147, 1.5, 27.0, 5.0, 3.8, 100, 'Durian per 100g'];
        $foods[] = ['buah', 'Alpukat', 160, 2.0, 9.0, 15.0, 7.0, 100, 'Alpukat per 100g'];
        $foods[] = ['buah', 'Mangga Harum Manis', 65, 0.7, 16.0, 0.3, 1.5, 100, 'Mangga harum manis per 100g'];
        $foods[] = ['buah', 'Salak', 82, 0.6, 20.0, 0.2, 2.0, 100, 'Salak pondoh per 100g'];
        $foods[] = ['buah', 'Rambutan', 68, 0.9, 16.0, 0.2, 0.9, 100, 'Rambutan per 100g'];
        $foods[] = ['buah', 'Duku', 60, 0.8, 15.0, 0.3, 1.0, 100, 'Duku per 100g'];
        $foods[] = ['buah', 'Markisa', 97, 2.2, 23.0, 0.7, 10.0, 100, 'Markisa per 100g'];
        $foods[] = ['buah', 'Strawberry', 32, 0.7, 8.0, 0.3, 2.0, 100, 'Strawberry per 100g'];
        $foods[] = ['buah', 'Pir', 57, 0.4, 15.0, 0.1, 3.1, 100, 'Pir per 100g'];
        $foods[] = ['buah', 'Kelapa Muda', 187, 1.0, 6.0, 18.0, 2.0, 100, 'Daging kelapa muda per 100g'];
        $foods[] = ['buah', 'Naga', 60, 1.0, 13.0, 0.4, 3.0, 100, 'Buah naga per 100g'];
        $foods[] = ['buah', 'Sirsak', 66, 1.0, 16.0, 0.3, 3.0, 100, 'Sirsak per 100g'];
        $foods[] = ['buah', 'Belimbing', 31, 1.0, 7.0, 0.3, 2.8, 100, 'Belimbing per 100g'];
        $foods[] = ['buah', 'Jambu Biji', 68, 2.6, 14.0, 1.0, 5.0, 100, 'Jambu biji per 100g'];
        $foods[] = ['buah', 'Pepaya Madu', 45, 0.5, 11.0, 0.3, 1.8, 100, 'Pepaya madu per 100g'];
        $foods[] = ['buah', 'Mangga Gedong Gincu', 70, 0.6, 17.0, 0.4, 1.5, 100, 'Mangga gedong gincu per 100g'];
        $foods[] = ['buah', 'Apel Fuji', 55, 0.3, 14.0, 0.2, 2.4, 100, 'Apel fuji per 100g'];
        $foods[] = ['buah', 'Apel Washington', 52, 0.3, 13.0, 0.2, 2.4, 100, 'Apel washington per 100g'];
        $foods[] = ['buah', 'Jeruk Mandarin', 53, 0.8, 13.0, 0.3, 1.8, 100, 'Jeruk mandarin per 100g'];
        $foods[] = ['buah', 'Jeruk Bali', 38, 0.7, 10.0, 0.1, 1.0, 100, 'Jeruk bali per 100g'];
        $foods[] = ['buah', 'Salak Bali', 85, 0.7, 21.0, 0.3, 2.0, 100, 'Salak bali per 100g'];
        $foods[] = ['buah', 'Pisang Raja', 92, 1.2, 23.0, 0.3, 2.2, 100, 'Pisang raja per 100g'];
        $foods[] = ['buah', 'Pisang Tanduk', 110, 1.5, 26.0, 0.5, 2.5, 100, 'Pisang tanduk per 100g'];

        // === MINUMAN (Indonesian Drinks) ===
        $foods[] = ['minuman', 'Air Putih', 0, 0.0, 0.0, 0.0, 0.0, 250, 'Air putih per gelas (250ml)'];
        $foods[] = ['minuman', 'Teh Panas', 2, 0.1, 0.5, 0.0, 0.0, 250, 'Teh tanpa gula per gelas'];
        $foods[] = ['minuman', 'Kopi Hitam', 2, 0.1, 0.0, 0.0, 0.0, 250, 'Kopi hitam tanpa gula per gelas'];
        $foods[] = ['minuman', 'Jus Alpukat', 150, 2.0, 12.0, 10.0, 5.0, 250, 'Jus alpukat dengan susu per gelas'];
        $foods[] = ['minuman', 'Jus Mangga', 120, 0.5, 30.0, 0.2, 1.0, 250, 'Jus mangga per gelas'];
        $foods[] = ['minuman', 'Jus Jeruk', 90, 1.0, 22.0, 0.2, 0.5, 250, 'Jus jeruk per gelas'];
        $foods[] = ['minuman', 'Es Teh Manis', 70, 0.1, 18.0, 0.0, 0.0, 250, 'Es teh dengan gula per gelas'];
        $foods[] = ['minuman', 'Susu Sapi', 150, 8.0, 12.0, 8.0, 0.0, 250, 'Susu sapi utuh per gelas'];
        $foods[] = ['minuman', 'Es Cendol', 180, 1.0, 35.0, 4.0, 1.0, 250, 'Es cendol dengan gula merah per gelas'];
        $foods[] = ['minuman', 'Es Dawet', 170, 1.0, 33.0, 3.0, 1.0, 250, 'Es dawet klenteng per gelas'];
        $foods[] = ['minuman', 'Es Teler', 200, 2.0, 30.0, 8.0, 2.0, 250, 'Es teler dengan alpukat dan kelapa per gelas'];
        $foods[] = ['minuman', 'Es Campur', 160, 1.0, 28.0, 4.0, 1.0, 250, 'Es campur dengan biji selasih per gelas'];
        $foods[] = ['minuman', 'Es Jeruk', 100, 0.5, 25.0, 0.2, 0.5, 250, 'Es jeruk per gelas'];
        $foods[] = ['minuman', 'Es Teh', 5, 0.1, 1.0, 0.0, 0.0, 250, 'Es teh tanpa gula per gelas'];
        $foods[] = ['minuman', 'Es Kopi', 50, 0.5, 6.0, 2.0, 0.0, 250, 'Es kopi dengan gula per gelas'];
        $foods[] = ['minuman', 'Teh Tarik', 90, 1.0, 15.0, 3.0, 0.0, 250, 'Teh tarik dengan susu per gelas'];
        $foods[] = ['minuman', 'Cappucino', 120, 4.0, 12.0, 6.0, 0.0, 250, 'Cappucino per gelas'];
        $foods[] = ['minuman', 'Latte', 130, 6.0, 13.0, 5.0, 0.0, 250, 'Latte per gelas'];
        $foods[] = ['minuman', 'Chocolate Panas', 180, 5.0, 25.0, 7.0, 2.0, 250, 'Coklat panas per gelas'];
        $foods[] = ['minuman', 'Air Kelapa', 46, 0.7, 9.0, 0.2, 1.1, 250, 'Air kelapa muda per gelas'];
        $foods[] = ['minuman', 'Es Kelapa Muda', 60, 0.5, 12.0, 1.0, 1.5, 250, 'Es kelapa muda per gelas'];
        $foods[] = ['minuman', 'Wedang Ronde', 140, 2.0, 25.0, 3.0, 1.0, 200, 'Wedang ronde dengan kacang per gelas'];
        $foods[] = ['minuman', 'Bandrek', 100, 1.0, 18.0, 2.0, 0.5, 200, 'Bandrek jahe hangat per gelas'];
        $foods[] = ['minuman', 'Bajigur', 120, 1.0, 22.0, 3.0, 0.5, 200, 'Bajigur jahe dan gula merah'];
        $foods[] = ['minuman', 'Es Sirsak', 100, 0.8, 22.0, 1.0, 2.0, 250, 'Es sirsak per gelas'];
        $foods[] = ['minuman', 'Es Alpukat', 160, 2.0, 15.0, 10.0, 4.0, 250, 'Es alpukat per gelas'];
        $foods[] = ['minuman', 'Es Durian', 200, 1.5, 35.0, 6.0, 3.0, 250, 'Es durian per gelas'];

        // === CAMILAN (Indonesian Snacks) ===
        $foods[] = ['camilan', 'Keripik Singkong', 150, 1.0, 20.0, 7.0, 1.0, 50, 'Keripik singkong per 50g'];
        $foods[] = ['camilan', 'Keripik Kentang', 160, 2.0, 15.0, 10.0, 1.0, 50, 'Keripik kentang per 50g'];
        $foods[] = ['camilan', 'Bakwan', 120, 3.0, 15.0, 5.0, 1.0, 50, 'Bakwan sayur per potong'];
        $foods[] = ['camilan', 'Tahu Isi', 100, 3.0, 12.0, 4.0, 1.0, 50, 'Tahu isi sayur per potong'];
        $foods[] = ['camilan', 'Mendoan', 90, 2.5, 10.0, 4.0, 0.5, 50, 'Tempe mendoan per potong'];
        $foods[] = ['camilan', 'Pempek', 130, 5.0, 15.0, 5.0, 0.5, 50, 'Pempek per potong (50g)'];
        $foods[] = ['camilan', 'Martabak Mini', 150, 3.0, 20.0, 6.0, 1.0, 50, 'Martabak mini per potong'];
        $foods[] = ['camilan', 'Lumpia', 110, 3.0, 15.0, 4.0, 1.0, 50, 'Lumpia basah per potong'];
        $foods[] = ['camilan', 'Lumpia Goreng', 140, 4.0, 12.0, 8.0, 1.0, 50, 'Lumpia goreng per potong'];
        $foods[] = ['camilan', 'Siomay', 140, 6.0, 12.0, 7.0, 1.0, 50, 'Siomay per potong (50g)'];
        $foods[] = ['camilan', 'Batagor', 180, 8.0, 10.0, 12.0, 1.0, 50, 'Batagor per potong (50g)'];
        $foods[] = ['camilan', 'Tahu Sumedang', 90, 4.0, 8.0, 4.0, 0.5, 40, 'Tahu Sumedang goreng per potong'];
        $foods[] = ['camilan', 'Tempe Goreng', 190, 15.0, 10.0, 11.0, 3.0, 100, 'Tempe goreng per 100g'];
        $foods[] = ['camilan', 'Tahu Goreng', 150, 8.0, 6.0, 9.0, 1.0, 100, 'Tahu goreng per 100g'];
        $foods[] = ['camilan', 'Kue Lumpur', 120, 2.0, 20.0, 3.0, 1.0, 50, 'Kue lumpur per potong'];
        $foods[] = ['camilan', 'Kue Pancong', 100, 1.5, 18.0, 2.0, 0.5, 50, 'Kue pancong per potong'];
        $foods[] = ['camilan', 'Kue Bugis', 90, 1.0, 18.0, 1.0, 0.5, 40, 'Kue bugis per potong'];
        $foods[] = ['camilan', 'Kue Klepon', 80, 1.0, 16.0, 1.0, 0.5, 25, 'Klepon per butir (25g)'];
        $foods[] = ['camilan', 'Kue Onde-onde', 90, 1.0, 18.0, 1.5, 0.5, 30, 'Onde-onde per butir (30g)'];
        $foods[] = ['camilan', 'Getuk Lindri', 110, 1.5, 25.0, 0.5, 1.0, 50, 'Getuk lindri per potong'];
        $foods[] = ['camilan', 'Cilok', 100, 2.0, 22.0, 0.5, 0.5, 50, 'Cilok per porsi (50g)'];
        $foods[] = ['camilan', 'Combro', 110, 2.0, 15.0, 4.0, 1.0, 50, 'Combro per potong'];
        $foods[] = ['camilan', 'Risoles', 130, 3.0, 15.0, 6.0, 1.0, 50, 'Risoles per potong'];

        // === FAST FOOD - MCDONALD'S ===
        $foods[] = ['fastfood_mcdonalds', 'Big Mac', 550, 25.0, 46.0, 30.0, 3.0, 215, 'Big Mac McDonalds per porsi (215g)'];
        $foods[] = ['fastfood_mcdonalds', 'Cheeseburger', 300, 15.0, 33.0, 12.0, 2.0, 115, 'Cheeseburger McDonalds per porsi (115g)'];
        $foods[] = ['fastfood_mcdonalds', 'Hamburger', 250, 12.0, 31.0, 9.0, 2.0, 100, 'Hamburger McDonalds per porsi (100g)'];
        $foods[] = ['fastfood_mcdonalds', 'Quarter Pounder', 520, 30.0, 42.0, 26.0, 3.0, 200, 'Quarter Pounder McDonalds per porsi (200g)'];
        $foods[] = ['fastfood_mcdonalds', 'McChicken', 400, 16.0, 41.0, 21.0, 2.0, 165, 'McChicken McDonalds per porsi (165g)'];
        $foods[] = ['fastfood_mcdonalds', 'Filet-O-Fish', 390, 15.0, 38.0, 19.0, 2.0, 140, 'Filet-O-Fish McDonalds per porsi (140g)'];
        $foods[] = ['fastfood_mcdonalds', 'McNuggets 6pcs', 280, 14.0, 18.0, 17.0, 1.0, 93, 'Chicken McNuggets 6 potong'];
        $foods[] = ['fastfood_mcdonalds', 'McNuggets 10pcs', 470, 24.0, 29.0, 28.0, 2.0, 155, 'Chicken McNuggets 10 potong'];
        $foods[] = ['fastfood_mcdonalds', 'French Fries Small', 230, 3.0, 29.0, 11.0, 2.0, 71, 'Kentang goreng small McDonalds'];
        $foods[] = ['fastfood_mcdonalds', 'French Fries Medium', 320, 4.0, 42.0, 15.0, 3.0, 117, 'Kentang goreng medium McDonalds'];
        $foods[] = ['fastfood_mcdonalds', 'French Fries Large', 490, 6.0, 64.0, 23.0, 5.0, 154, 'Kentang goreng large McDonalds'];
        $foods[] = ['fastfood_mcdonalds', 'Apple Pie', 240, 2.0, 34.0, 11.0, 2.0, 90, 'Apple pie McDonalds per porsi'];
        $foods[] = ['fastfood_mcdonalds', 'McFlurry Oreo', 360, 7.0, 56.0, 12.0, 1.0, 160, 'McFlurry Oreo McDonalds per porsi'];
        $foods[] = ['fastfood_mcdonalds', 'McFlurry M&M', 380, 8.0, 58.0, 13.0, 1.0, 160, 'McFlurry M&M McDonalds per porsi'];
        $foods[] = ['fastfood_mcdonalds', 'Coca Cola Small', 140, 0.0, 39.0, 0.0, 0.0, 355, 'Coca cola small McDonalds (355ml)'];
        $foods[] = ['fastfood_mcdonalds', 'Coca Cola Medium', 210, 0.0, 58.0, 0.0, 0.0, 500, 'Coca cola medium McDonalds (500ml)'];
        $foods[] = ['fastfood_mcdonalds', 'Coca Cola Large', 290, 0.0, 80.0, 0.0, 0.0, 650, 'Coca cola large McDonalds (650ml)'];
        $foods[] = ['fastfood_mcdonalds', 'Sprite Small', 140, 0.0, 38.0, 0.0, 0.0, 355, 'Sprite small McDonalds (355ml)'];
        $foods[] = ['fastfood_mcdonalds', 'Coffee Small', 5, 0.0, 1.0, 0.0, 0.0, 300, 'Kopi hitam small McDonalds'];
        $foods[] = ['fastfood_mcdonalds', 'McDouble', 400, 22.0, 33.0, 23.0, 2.0, 145, 'McDouble McDonalds per porsi'];
        $foods[] = ['fastfood_mcdonalds', 'Double Cheeseburger', 450, 25.0, 34.0, 27.0, 2.0, 160, 'Double Cheeseburger McDonalds'];
        $foods[] = ['fastfood_mcdonalds', 'Bacon McDouble', 430, 24.0, 33.0, 25.0, 2.0, 150, 'Bacon McDouble McDonalds'];
        $foods[] = ['fastfood_mcdonalds', 'Crispy Chicken Sandwich', 470, 20.0, 45.0, 22.0, 2.0, 180, 'Crispy Chicken Sandwich McDonalds'];
        $foods[] = ['fastfood_mcdonalds', 'Deluxe McCrispy', 520, 24.0, 48.0, 26.0, 2.0, 200, 'Deluxe McCrispy McDonalds'];
        $foods[] = ['fastfood_mcdonalds', 'Spicy McCrispy', 530, 25.0, 48.0, 27.0, 2.0, 200, 'Spicy McCrispy McDonalds'];
        $foods[] = ['fastfood_mcdonalds', 'Sausage McMuffin', 400, 16.0, 32.0, 24.0, 1.0, 130, 'Sausage McMuffin McDonalds'];
        $foods[] = ['fastfood_mcdonalds', 'Bacon Egg McMuffin', 390, 19.0, 31.0, 21.0, 1.0, 145, 'Bacon Egg McMuffin McDonalds'];
        $foods[] = ['fastfood_mcdonalds', 'Hotcakes', 350, 9.0, 58.0, 9.0, 3.0, 220, 'Hotcakes McDonalds per porsi'];
        $foods[] = ['fastfood_mcdonalds', 'Hash Brown', 150, 2.0, 15.0, 9.0, 2.0, 75, 'Hash brown McDonalds per porsi'];
        $foods[] = ['fastfood_mcdonalds', 'Vanilla Cone', 200, 5.0, 32.0, 6.0, 0.0, 100, 'Soft serve vanilla cone McDonalds'];
        $foods[] = ['fastfood_mcdonalds', 'McFlurry KitKat', 370, 7.0, 57.0, 13.0, 1.0, 160, 'McFlurry KitKat McDonalds'];

        // === FAST FOOD - KFC ===
        $foods[] = ['fastfood_kfc', 'Original Recipe Chicken', 220, 14.0, 8.0, 15.0, 1.0, 100, 'Ayam goreng original KFC per potong'];
        $foods[] = ['fastfood_kfc', 'Crispy Chicken', 250, 13.0, 10.0, 18.0, 1.0, 100, 'Ayam crispy KFC per potong'];
        $foods[] = ['fastfood_kfc', 'Zinger Burger', 450, 19.0, 42.0, 24.0, 3.0, 170, 'Zinger Burger KFC per porsi'];
        $foods[] = ['fastfood_kfc', 'Zinger Burger Double', 580, 28.0, 44.0, 32.0, 4.0, 220, 'Zinger Burger Double KFC'];
        $foods[] = ['fastfood_kfc', 'Tower Burger', 520, 22.0, 48.0, 28.0, 3.0, 200, 'Tower Burger KFC per porsi'];
        $foods[] = ['fastfood_kfc', 'Colonel Burger', 380, 18.0, 38.0, 18.0, 2.0, 150, 'Colonel Burger KFC per porsi'];
        $foods[] = ['fastfood_kfc', 'Chicken Bucket 6pcs', 1320, 84.0, 48.0, 90.0, 6.0, 600, 'Bucket ayam 6 potong KFC'];
        $foods[] = ['fastfood_kfc', 'Chicken Bucket 10pcs', 2200, 140.0, 80.0, 150.0, 10.0, 1000, 'Bucket ayam 10 potong KFC'];
        $foods[] = ['fastfood_kfc', 'Popcorn Chicken Small', 290, 14.0, 18.0, 18.0, 2.0, 90, 'Popcorn chicken small KFC'];
        $foods[] = ['fastfood_kfc', 'Popcorn Chicken Large', 480, 24.0, 30.0, 30.0, 3.0, 150, 'Popcorn chicken large KFC'];
        $foods[] = ['fastfood_kfc', 'French Fries Small', 230, 3.0, 29.0, 11.0, 2.0, 71, 'Kentang goreng small KFC'];
        $foods[] = ['fastfood_kfc', 'French Fries Medium', 320, 4.0, 42.0, 15.0, 3.0, 117, 'Kentang goreng medium KFC'];
        $foods[] = ['fastfood_kfc', 'French Fries Large', 490, 6.0, 64.0, 23.0, 5.0, 154, 'Kentang goreng large KFC'];
        $foods[] = ['fastfood_kfc', 'Mashed Potato', 110, 2.0, 18.0, 4.0, 1.0, 100, 'Mashed potato KFC per porsi'];
        $foods[] = ['fastfood_kfc', 'Coleslaw', 150, 2.0, 12.0, 11.0, 2.0, 100, 'Coleslaw KFC per porsi'];
        $foods[] = ['fastfood_kfc', 'Corn', 90, 2.0, 18.0, 1.0, 2.0, 100, 'Jagung manis rebus KFC'];
        $foods[] = ['fastfood_kfc', 'Choco Pot', 240, 4.0, 30.0, 12.0, 2.0, 100, 'Choco pot KFC per porsi'];
        $foods[] = ['fastfood_kfc', 'Pepsi Small', 140, 0.0, 39.0, 0.0, 0.0, 355, 'Pepsi small KFC (355ml)'];
        $foods[] = ['fastfood_kfc', 'Pepsi Medium', 210, 0.0, 58.0, 0.0, 0.0, 500, 'Pepsi medium KFC (500ml)'];
        $foods[] = ['fastfood_kfc', 'Pepsi Large', 290, 0.0, 80.0, 0.0, 0.0, 650, 'Pepsi large KFC (650ml)'];
        $foods[] = ['fastfood_kfc', 'Mountain Dew Small', 150, 0.0, 40.0, 0.0, 0.0, 355, 'Mountain Dew small KFC'];
        $foods[] = ['fastfood_kfc', 'Chicken Wrap', 350, 15.0, 35.0, 16.0, 2.0, 140, 'Chicken wrap KFC per porsi'];
        $foods[] = ['fastfood_kfc', 'Rice Box', 480, 12.0, 65.0, 18.0, 2.0, 350, 'Nasi dengan ayam dan sayur KFC'];
        $foods[] = ['fastfood_kfc', 'Spicy Rice Bowl', 520, 14.0, 68.0, 22.0, 3.0, 380, 'Spicy rice bowl KFC'];
        $foods[] = ['fastfood_kfc', 'Krispy Chicken Sandwich', 420, 18.0, 40.0, 20.0, 2.0, 160, 'Krispy chicken sandwich KFC'];
        $foods[] = ['fastfood_kfc', 'Original Hot & Crispy', 260, 15.0, 9.0, 18.0, 1.0, 100, 'Ayam hot & crispy KFC per potong'];
        $foods[] = ['fastfood_kfc', 'Extra Crispy', 290, 14.0, 11.0, 22.0, 1.0, 100, 'Ayam extra crispy KFC per potong'];
        $foods[] = ['fastfood_kfc', 'Grilled Chicken', 160, 22.0, 2.0, 8.0, 0.0, 100, 'Ayam panggang KFC per potong'];
        $foods[] = ['fastfood_kfc', 'Boneless Chicken', 210, 16.0, 10.0, 13.0, 1.0, 100, 'Ayam boneless KFC per porsi'];

        // === FAST FOOD - BURGER KING ===
        $foods[] = ['fastfood_burgerking', 'Whopper', 660, 28.0, 49.0, 40.0, 3.0, 270, 'Whopper Burger King per porsi'];
        $foods[] = ['fastfood_burgerking', 'Whopper Jr', 390, 18.0, 36.0, 22.0, 2.0, 170, 'Whopper Jr Burger King'];
        $foods[] = ['fastfood_burgerking', 'Double Whopper', 920, 44.0, 50.0, 60.0, 4.0, 380, 'Double Whopper Burger King'];
        $foods[] = ['fastfood_burgerking', 'Cheeseburger', 300, 15.0, 33.0, 12.0, 2.0, 115, 'Cheeseburger Burger King'];
        $foods[] = ['fastfood_burgerking', 'Hamburger', 240, 12.0, 30.0, 9.0, 2.0, 100, 'Hamburger Burger King'];
        $foods[] = ['fastfood_burgerking', 'Chicken Fries', 310, 13.0, 24.0, 18.0, 2.0, 95, 'Chicken Fries Burger King'];
        $foods[] = ['fastfood_burgerking', 'French Fries Small', 230, 3.0, 29.0, 11.0, 2.0, 71, 'Kentang goreng small BK'];
        $foods[] = ['fastfood_burgerking', 'French Fries Medium', 320, 4.0, 42.0, 15.0, 3.0, 117, 'Kentang goreng medium BK'];
        $foods[] = ['fastfood_burgerking', 'French Fries Large', 490, 6.0, 64.0, 23.0, 5.0, 154, 'Kentang goreng large BK'];
        $foods[] = ['fastfood_burgerking', 'Onion Rings', 350, 4.0, 35.0, 22.0, 3.0, 100, 'Onion rings Burger King'];
        $foods[] = ['fastfood_burgerking', 'Chicken Sandwich', 440, 20.0, 40.0, 22.0, 2.0, 170, 'Chicken sandwich Burger King'];
        $foods[] = ['fastfood_burgerking', 'Bacon King', 1150, 48.0, 52.0, 82.0, 4.0, 350, 'Bacon King Burger King'];
        $foods[] = ['fastfood_burgerking', 'Rodeo Burger', 340, 16.0, 35.0, 15.0, 2.0, 130, 'Rodeo Burger Burger King'];
        $foods[] = ['fastfood_burgerking', 'Chicken Jr', 290, 12.0, 32.0, 12.0, 1.0, 120, 'Chicken Jr Burger King'];
        $foods[] = ['fastfood_burgerking', 'Coca Cola Small', 140, 0.0, 39.0, 0.0, 0.0, 355, 'Coca cola small BK'];
        $foods[] = ['fastfood_burgerking', 'Coca Cola Medium', 210, 0.0, 58.0, 0.0, 0.0, 500, 'Coca cola medium BK'];
        $foods[] = ['fastfood_burgerking', 'Coca Cola Large', 290, 0.0, 80.0, 0.0, 0.0, 650, 'Coca cola large BK'];
        $foods[] = ['fastfood_burgerking', 'Sprite Small', 140, 0.0, 38.0, 0.0, 0.0, 355, 'Sprite small BK'];
        $foods[] = ['fastfood_burgerking', 'Coffee Small', 5, 0.0, 1.0, 0.0, 0.0, 300, 'Kopi hitam small BK'];
        $foods[] = ['fastfood_burgerking', 'Soft Serve Cone', 200, 5.0, 32.0, 6.0, 0.0, 100, 'Soft serve cone BK'];
        $foods[] = ['fastfood_burgerking', 'Hershey Sundae Pie', 330, 4.0, 41.0, 16.0, 2.0, 110, 'Hershey sundae pie BK'];
        $foods[] = ['fastfood_burgerking', 'Royal Perfection', 540, 26.0, 46.0, 28.0, 3.0, 210, 'Royal Perfection Burger King'];
        $foods[] = ['fastfood_burgerking', 'Steakhouse Burger', 830, 42.0, 50.0, 52.0, 4.0, 280, 'Steakhouse Burger Burger King'];
        $foods[] = ['fastfood_burgerking', 'Mushroom Swiss Burger', 590, 28.0, 45.0, 34.0, 3.0, 220, 'Mushroom Swiss Burger BK'];
        $foods[] = ['fastfood_burgerking', 'BBQ Bacon Whopper', 780, 32.0, 52.0, 48.0, 4.0, 280, 'BBQ Bacon Whopper BK'];
        $foods[] = ['fastfood_burgerking', 'Chicken Tenders 3pcs', 330, 16.0, 22.0, 20.0, 2.0, 100, 'Chicken tenders 3 potong BK'];

        // === FAST FOOD - PIZZA HUT ===
        $foods[] = ['fastfood_pizzahut', 'Personal Pan Pizza Cheese', 590, 24.0, 72.0, 24.0, 4.0, 230, 'Personal pan pizza cheese Pizza Hut'];
        $foods[] = ['fastfood_pizzahut', 'Personal Pan Pizza Pepperoni', 650, 26.0, 74.0, 28.0, 4.0, 230, 'Personal pan pizza pepperoni Pizza Hut'];
        $foods[] = ['fastfood_pizzahut', 'Personal Pan Pizza Supreme', 720, 28.0, 78.0, 32.0, 5.0, 230, 'Personal pan pizza supreme Pizza Hut'];
        $foods[] = ['fastfood_pizzahut', 'Medium Pizza Cheese', 880, 36.0, 108.0, 36.0, 6.0, 345, 'Medium pizza cheese Pizza Hut'];
        $foods[] = ['fastfood_pizzahut', 'Medium Pizza Pepperoni', 970, 39.0, 111.0, 42.0, 6.0, 345, 'Medium pizza pepperoni Pizza Hut'];
        $foods[] = ['fastfood_pizzahut', 'Large Pizza Cheese', 1280, 52.0, 156.0, 52.0, 8.0, 500, 'Large pizza cheese Pizza Hut'];
        $foods[] = ['fastfood_pizzahut', 'Large Pizza Pepperoni', 1410, 57.0, 162.0, 60.0, 9.0, 500, 'Large pizza pepperoni Pizza Hut'];
        $foods[] = ['fastfood_pizzahut', 'Garlic Bread', 180, 4.0, 25.0, 7.0, 1.0, 80, 'Garlic bread Pizza Hut per porsi'];
        $foods[] = ['fastfood_pizzahut', 'Garlic Cheese Bread', 240, 6.0, 28.0, 11.0, 2.0, 90, 'Garlic cheese bread Pizza Hut'];
        $foods[] = ['fastfood_pizzahut', 'Chicken Wings 6pcs', 320, 18.0, 2.0, 26.0, 0.0, 150, 'Chicken wings 6 potong Pizza Hut'];
        $foods[] = ['fastfood_pizzahut', 'Chicken Wings 12pcs', 640, 36.0, 4.0, 52.0, 0.0, 300, 'Chicken wings 12 potong Pizza Hut'];
        $foods[] = ['fastfood_pizzahut', 'Salad Bar', 80, 3.0, 12.0, 3.0, 4.0, 150, 'Salad bar Pizza Hut per porsi'];
        $foods[] = ['fastfood_pizzahut', 'Coca Cola Small', 140, 0.0, 39.0, 0.0, 0.0, 355, 'Coca cola small PH'];
        $foods[] = ['fastfood_pizzahut', 'Coca Cola Medium', 210, 0.0, 58.0, 0.0, 0.0, 500, 'Coca cola medium PH'];
        $foods[] = ['fastfood_pizzahut', 'Coca Cola Large', 290, 0.0, 80.0, 0.0, 0.0, 650, 'Coca cola large PH'];
        $foods[] = ['fastfood_pizzahut', 'Ice Cream Sundae', 280, 6.0, 45.0, 10.0, 0.0, 150, 'Ice cream sundae PH'];
        $foods[] = ['fastfood_pizzahut', 'Chocolate Lava Cake', 320, 5.0, 42.0, 15.0, 2.0, 120, 'Chocolate lava cake PH'];
        $foods[] = ['fastfood_pizzahut', 'Stuffed Crust Pizza Personal', 680, 26.0, 74.0, 32.0, 4.0, 230, 'Stuffed crust personal PH'];
        $foods[] = ['fastfood_pizzahut', 'Cheesy Bites Pizza Personal', 720, 28.0, 76.0, 34.0, 4.0, 230, 'Cheesy bites pizza personal PH'];
        $foods[] = ['fastfood_pizzahut', 'Pasta Carbonara', 450, 15.0, 48.0, 22.0, 2.0, 250, 'Pasta carbonara PH per porsi'];
        $foods[] = ['fastfood_pizzahut', 'Pasta Bolognese', 420, 18.0, 45.0, 18.0, 3.0, 250, 'Pasta bolognese PH per porsi'];
        $foods[] = ['fastfood_pizzahut', 'Spaghetti Aglio Olio', 380, 12.0, 42.0, 18.0, 2.0, 250, 'Spaghetti aglio olio PH'];

        // === FAST FOOD - DOMINO'S PIZZA ===
        $foods[] = ['fastfood_dominos', 'Medium Pizza Cheese', 840, 34.0, 102.0, 34.0, 6.0, 320, 'Medium pizza cheese Dominos'];
        $foods[] = ['fastfood_dominos', 'Medium Pizza Pepperoni', 920, 37.0, 106.0, 40.0, 6.0, 320, 'Medium pizza pepperoni Dominos'];
        $foods[] = ['fastfood_dominos', 'Medium Pizza BBQ Chicken', 950, 38.0, 108.0, 42.0, 5.0, 320, 'Medium pizza BBQ chicken Dominos'];
        $foods[] = ['fastfood_dominos', 'Large Pizza Cheese', 1220, 50.0, 148.0, 50.0, 8.0, 460, 'Large pizza cheese Dominos'];
        $foods[] = ['fastfood_dominos', 'Large Pizza Pepperoni', 1340, 55.0, 154.0, 58.0, 9.0, 460, 'Large pizza pepperoni Dominos'];
        $foods[] = ['fastfood_dominos', 'Breadsticks', 200, 6.0, 32.0, 6.0, 2.0, 100, 'Breadsticks Dominos per porsi'];
        $foods[] = ['fastfood_dominos', 'Cinnamon Bread Twists', 320, 5.0, 52.0, 10.0, 2.0, 120, 'Cinnamon bread twists Dominos'];
        $foods[] = ['fastfood_dominos', 'Chicken Wings 8pcs', 420, 24.0, 4.0, 34.0, 0.0, 200, 'Chicken wings 8 potong Dominos'];
        $foods[] = ['fastfood_dominos', 'Chocolate Lava Crunch Cake', 340, 5.0, 44.0, 16.0, 2.0, 120, 'Chocolate lava cake Dominos'];
        $foods[] = ['fastfood_dominos', 'Coca Cola Small', 140, 0.0, 39.0, 0.0, 0.0, 355, 'Coca cola small Dominos'];
        $foods[] = ['fastfood_dominos', 'Coca Cola Medium', 210, 0.0, 58.0, 0.0, 0.0, 500, 'Coca cola medium Dominos'];
        $foods[] = ['fastfood_dominos', 'Coca Cola Large', 290, 0.0, 80.0, 0.0, 0.0, 650, 'Coca cola large Dominos'];
        $foods[] = ['fastfood_dominos', 'Sprite Small', 140, 0.0, 38.0, 0.0, 0.0, 355, 'Sprite small Dominos'];
        $foods[] = ['fastfood_dominos', 'Mountain Dew Small', 150, 0.0, 40.0, 0.0, 0.0, 355, 'Mountain Dew small Dominos'];

        // === FAST FOOD - STARBUCKS ===
        $foods[] = ['fastfood_starbucks', 'Caffe Latte Tall', 150, 8.0, 17.0, 6.0, 0.0, 355, 'Caffe latte tall Starbucks (355ml)'];
        $foods[] = ['fastfood_starbucks', 'Caffe Latte Grande', 190, 10.0, 21.0, 7.0, 0.0, 473, 'Caffe latte grande Starbucks (473ml)'];
        $foods[] = ['fastfood_starbucks', 'Caffe Latte Venti', 230, 12.0, 26.0, 8.0, 0.0, 591, 'Caffe latte venti Starbucks (591ml)'];
        $foods[] = ['fastfood_starbucks', 'Cappuccino Tall', 140, 8.0, 14.0, 6.0, 0.0, 355, 'Cappuccino tall Starbucks'];
        $foods[] = ['fastfood_starbucks', 'Cappuccino Grande', 180, 10.0, 18.0, 7.0, 0.0, 473, 'Cappuccino grande Starbucks'];
        $foods[] = ['fastfood_starbucks', 'Caramel Macchiato Tall', 250, 9.0, 34.0, 9.0, 0.0, 355, 'Caramel macchiato tall Starbucks'];
        $foods[] = ['fastfood_starbucks', 'Caramel Macchiato Grande', 320, 11.0, 42.0, 12.0, 0.0, 473, 'Caramel macchiato grande Starbucks'];
        $foods[] = ['fastfood_starbucks', 'Mocha Tall', 290, 9.0, 35.0, 11.0, 1.0, 355, 'Mocha tall Starbucks'];
        $foods[] = ['fastfood_starbucks', 'Mocha Grande', 370, 11.0, 45.0, 14.0, 1.0, 473, 'Mocha grande Starbucks'];
        $foods[] = ['fastfood_starbucks', 'White Chocolate Mocha Tall', 350, 11.0, 42.0, 14.0, 1.0, 355, 'White chocolate mocha tall Starbucks'];
        $foods[] = ['fastfood_starbucks', 'Frappuccino Coffee Tall', 200, 4.0, 35.0, 6.0, 1.0, 355, 'Coffee frappuccino tall Starbucks'];
        $foods[] = ['fastfood_starbucks', 'Frappuccino Coffee Grande', 260, 5.0, 46.0, 8.0, 1.0, 473, 'Coffee frappuccino grande Starbucks'];
        $foods[] = ['fastfood_starbucks', 'Frappuccino Mocha Tall', 240, 5.0, 42.0, 8.0, 2.0, 355, 'Mocha frappuccino tall Starbucks'];
        $foods[] = ['fastfood_starbucks', 'Frappuccino Mocha Grande', 310, 7.0, 54.0, 10.0, 2.0, 473, 'Mocha frappuccino grande Starbucks'];
        $foods[] = ['fastfood_starbucks', 'Espresso Shot Single', 5, 0.2, 1.0, 0.1, 0.0, 30, 'Espresso single shot Starbucks'];
        $foods[] = ['fastfood_starbucks', 'Americano Tall', 5, 0.0, 1.0, 0.0, 0.0, 355, 'Americano tall Starbucks'];
        $foods[] = ['fastfood_starbucks', 'Tea Latte Tall', 130, 6.0, 18.0, 4.0, 0.0, 355, 'Tea latte tall Starbucks'];
        $foods[] = ['fastfood_starbucks', 'Green Tea Latte Tall', 180, 6.0, 28.0, 5.0, 1.0, 355, 'Green tea latte tall Starbucks'];
        $foods[] = ['fastfood_starbucks', 'Croissant', 280, 6.0, 32.0, 14.0, 2.0, 70, 'Croissant Starbucks per potong'];
        $foods[] = ['fastfood_starbucks', 'Chocolate Croissant', 340, 7.0, 36.0, 18.0, 2.0, 80, 'Chocolate croissant Starbucks'];
        $foods[] = ['fastfood_starbucks', 'Blueberry Muffin', 350, 6.0, 42.0, 18.0, 2.0, 95, 'Blueberry muffin Starbucks'];
        $foods[] = ['fastfood_starbucks', 'Banana Nut Bread', 330, 7.0, 40.0, 16.0, 2.0, 90, 'Banana nut bread Starbucks'];
        $foods[] = ['fastfood_starbucks', 'Lemon Pound Cake', 380, 5.0, 45.0, 20.0, 1.0, 100, 'Lemon pound cake Starbucks'];
        $foods[] = ['fastfood_starbucks', 'Cheesecake', 320, 7.0, 38.0, 18.0, 1.0, 100, 'Cheesecake Starbucks per potong'];
        $foods[] = ['fastfood_starbucks', 'Chocolate Cake', 390, 6.0, 48.0, 20.0, 2.0, 100, 'Chocolate cake Starbucks'];
        $foods[] = ['fastfood_starbucks', 'Tiramisu', 340, 7.0, 42.0, 16.0, 1.0, 100, 'Tiramisu Starbucks per potong'];

        // === FAST FOOD - DUNKIN DONUTS ===
        $foods[] = ['fastfood_dunkin', 'Glazed Donut', 260, 4.0, 33.0, 14.0, 1.0, 60, 'Donut glaze Dunkin per buah'];
        $foods[] = ['fastfood_dunkin', 'Chocolate Donut', 300, 4.0, 36.0, 16.0, 1.0, 70, 'Donut coklat Dunkin per buah'];
        $foods[] = ['fastfood_dunkin', 'Strawberry Donut', 290, 4.0, 35.0, 15.0, 1.0, 70, 'Donut strawberry Dunkin per buah'];
        $foods[] = ['fastfood_dunkin', 'Boston Kreme', 330, 5.0, 40.0, 17.0, 1.0, 85, 'Boston kreme Dunkin per buah'];
        $foods[] = ['fastfood_dunkin', 'Jelly Donut', 290, 4.0, 37.0, 14.0, 1.0, 70, 'Donut selai Dunkin per buah'];
        $foods[] = ['fastfood_dunkin', 'Powdered Donut', 320, 4.0, 39.0, 16.0, 1.0, 75, 'Donut bubuk Dunkin per buah'];
        $foods[] = ['fastfood_dunkin', 'Maple Bar', 360, 5.0, 42.0, 18.0, 1.0, 90, 'Maple bar Dunkin per potong'];
        $foods[] = ['fastfood_dunkin', 'Long John', 340, 5.0, 40.0, 17.0, 1.0, 85, 'Long John Dunkin per potong'];
        $foods[] = ['fastfood_dunkin', 'Coffee Original Small', 5, 0.0, 1.0, 0.0, 0.0, 300, 'Kopi original small Dunkin'];
        $foods[] = ['fastfood_dunkin', 'Coffee Original Medium', 5, 0.0, 1.0, 0.0, 0.0, 400, 'Kopi original medium Dunkin'];
        $foods[] = ['fastfood_dunkin', 'Coffee Original Large', 5, 0.0, 1.0, 0.0, 0.0, 500, 'Kopi original large Dunkin'];
        $foods[] = ['fastfood_dunkin', 'Iced Coffee Small', 80, 1.0, 12.0, 3.0, 0.0, 300, 'Es kopi small Dunkin'];
        $foods[] = ['fastfood_dunkin', 'Iced Coffee Medium', 110, 2.0, 16.0, 4.0, 0.0, 400, 'Es kopi medium Dunkin'];
        $foods[] = ['fastfood_dunkin', 'Iced Coffee Large', 150, 3.0, 22.0, 6.0, 0.0, 500, 'Es kopi large Dunkin'];
        $foods[] = ['fastfood_dunkin', 'Hot Chocolate Small', 200, 6.0, 28.0, 8.0, 2.0, 300, 'Coklat panas small Dunkin'];
        $foods[] = ['fastfood_dunkin', 'Hot Chocolate Medium', 260, 8.0, 36.0, 10.0, 2.0, 400, 'Coklat panas medium Dunkin'];
        $foods[] = ['fastfood_dunkin', 'Munchkins Box', 420, 6.0, 60.0, 20.0, 2.0, 200, 'Munchkins box Dunkin 25 potong'];
        $foods[] = ['fastfood_dunkin', 'Hash Brown', 150, 2.0, 15.0, 9.0, 2.0, 75, 'Hash brown Dunkin per porsi'];
        $foods[] = ['fastfood_dunkin', 'Breakfast Sandwich', 420, 14.0, 38.0, 22.0, 2.0, 150, 'Breakfast sandwich Dunkin'];

        // === FAST FOOD - A&W ===
        $foods[] = ['fastfood_aw', 'Root Beer Float', 250, 3.0, 45.0, 8.0, 0.0, 355, 'Root beer float A&W per gelas'];
        $foods[] = ['fastfood_aw', 'Root Beer Small', 140, 0.0, 38.0, 0.0, 0.0, 355, 'Root beer small A&W'];
        $foods[] = ['fastfood_aw', 'Root Beer Medium', 210, 0.0, 57.0, 0.0, 0.0, 500, 'Root beer medium A&W'];
        $foods[] = ['fastfood_aw', 'Root Beer Large', 290, 0.0, 79.0, 0.0, 0.0, 650, 'Root beer large A&W'];
        $foods[] = ['fastfood_aw', 'Coney Dog', 320, 10.0, 30.0, 18.0, 1.0, 150, 'Coney dog A&W per potong'];
        $foods[] = ['fastfood_aw', 'Cheeseburger', 280, 14.0, 31.0, 11.0, 2.0, 110, 'Cheeseburger A&W per porsi'];
        $foods[] = ['fastfood_aw', 'Hamburger', 240, 12.0, 29.0, 8.0, 2.0, 100, 'Hamburger A&W per porsi'];
        $foods[] = ['fastfood_aw', 'Chicken Burger', 350, 14.0, 36.0, 16.0, 2.0, 140, 'Chicken burger A&W'];
        $foods[] = ['fastfood_aw', 'French Fries Small', 230, 3.0, 29.0, 11.0, 2.0, 71, 'Kentang goreng small A&W'];
        $foods[] = ['fastfood_aw', 'French Fries Medium', 320, 4.0, 42.0, 15.0, 3.0, 117, 'Kentang goreng medium A&W'];
        $foods[] = ['fastfood_aw', 'French Fries Large', 490, 6.0, 64.0, 23.0, 5.0, 154, 'Kentang goreng large A&W'];
        $foods[] = ['fastfood_aw', 'Onion Rings', 350, 4.0, 35.0, 22.0, 3.0, 100, 'Onion rings A&W per porsi'];
        $foods[] = ['fastfood_aw', 'Chicken Strip 3pcs', 330, 16.0, 22.0, 20.0, 2.0, 100, 'Chicken strips 3 potong A&W'];
        $foods[] = ['fastfood_aw', 'Ice Cream Cone', 200, 5.0, 32.0, 6.0, 0.0, 100, 'Soft serve cone A&W per porsi'];
        $foods[] = ['fastfood_aw', 'Milkshake Vanilla', 380, 9.0, 55.0, 14.0, 1.0, 355, 'Milkshake vanilla A&W per gelas'];
        $foods[] = ['fastfood_aw', 'Milkshake Chocolate', 420, 10.0, 60.0, 16.0, 2.0, 355, 'Milkshake coklat A&W per gelas'];
        $foods[] = ['fastfood_aw', 'Milkshake Strawberry', 400, 9.0, 58.0, 15.0, 1.0, 355, 'Milkshake strawberry A&W per gelas'];
        $foods[] = ['fastfood_aw', 'Chicken Wrap', 340, 14.0, 34.0, 15.0, 2.0, 130, 'Chicken wrap A&W per porsi'];
        $foods[] = ['fastfood_aw', 'Cheese Fries', 380, 7.0, 38.0, 20.0, 3.0, 150, 'Kentang goreng keju A&W'];

        // === FAST FOOD - TEXAS CHICKEN ===
        $foods[] = ['fastfood_texaschicken', 'Original Fried Chicken', 230, 15.0, 9.0, 16.0, 1.0, 100, 'Ayam goreng original Texas Chicken'];
        $foods[] = ['fastfood_texaschicken', 'Spicy Fried Chicken', 240, 14.0, 10.0, 17.0, 1.0, 100, 'Ayam goreng pedas Texas Chicken'];
        $foods[] = ['fastfood_texaschicken', 'Crispy Chicken Sandwich', 430, 18.0, 40.0, 21.0, 2.0, 160, 'Crispy chicken sandwich Texas Chicken'];
        $foods[] = ['fastfood_texaschicken', 'Spicy Chicken Sandwich', 450, 18.0, 41.0, 23.0, 2.0, 160, 'Spicy chicken sandwich Texas Chicken'];
        $foods[] = ['fastfood_texaschicken', 'French Fries Small', 230, 3.0, 29.0, 11.0, 2.0, 71, 'Kentang goreng small Texas Chicken'];
        $foods[] = ['fastfood_texaschicken', 'French Fries Medium', 320, 4.0, 42.0, 15.0, 3.0, 117, 'Kentang goreng medium Texas Chicken'];
        $foods[] = ['fastfood_texaschicken', 'French Fries Large', 490, 6.0, 64.0, 23.0, 5.0, 154, 'Kentang goreng large Texas Chicken'];
        $foods[] = ['fastfood_texaschicken', 'Mashed Potato', 110, 2.0, 18.0, 4.0, 1.0, 100, 'Mashed potato Texas Chicken'];
        $foods[] = ['fastfood_texaschicken', 'Coleslaw', 150, 2.0, 12.0, 11.0, 2.0, 100, 'Coleslaw Texas Chicken'];
        $foods[] = ['fastfood_texaschicken', 'Chicken Bucket 8pcs', 1760, 112.0, 64.0, 120.0, 8.0, 800, 'Bucket ayam 8 potong Texas Chicken'];

        // === FAST FOOD - POPEYES ===
        $foods[] = ['fastfood_popeyes', 'Spicy Chicken Sandwich', 480, 20.0, 44.0, 24.0, 2.0, 170, 'Spicy chicken sandwich Popeyes'];
        $foods[] = ['fastfood_popeyes', 'Classic Chicken Sandwich', 460, 20.0, 42.0, 22.0, 2.0, 170, 'Classic chicken sandwich Popeyes'];
        $foods[] = ['fastfood_popeyes', 'Original Fried Chicken', 220, 14.0, 8.0, 15.0, 1.0, 100, 'Ayam goreng original Popeyes'];
        $foods[] = ['fastfood_popeyes', 'Spicy Fried Chicken', 230, 13.0, 9.0, 16.0, 1.0, 100, 'Ayam goreng pedas Popeyes'];
        $foods[] = ['fastfood_popeyes', 'French Fries Small', 230, 3.0, 29.0, 11.0, 2.0, 71, 'Kentang goreng small Popeyes'];
        $foods[] = ['fastfood_popeyes', 'French Fries Medium', 320, 4.0, 42.0, 15.0, 3.0, 117, 'Kentang goreng medium Popeyes'];
        $foods[] = ['fastfood_popeyes', 'French Fries Large', 490, 6.0, 64.0, 23.0, 5.0, 154, 'Kentang goreng large Popeyes'];
        $foods[] = ['fastfood_popeyes', 'Cajun Fries Small', 250, 3.0, 30.0, 12.0, 2.0, 75, 'Cajun fries small Popeyes'];
        $foods[] = ['fastfood_popeyes', 'Cajun Fries Medium', 340, 4.0, 44.0, 16.0, 3.0, 120, 'Cajun fries medium Popeyes'];
        $foods[] = ['fastfood_popeyes', 'Red Beans Rice', 220, 6.0, 38.0, 5.0, 6.0, 150, 'Nasi merah kacang merah Popeyes'];
        $foods[] = ['fastfood_popeyes', 'Mashed Potato', 110, 2.0, 18.0, 4.0, 1.0, 100, 'Mashed potato Popeyes'];
        $foods[] = ['fastfood_popeyes', 'Coleslaw', 150, 2.0, 12.0, 11.0, 2.0, 100, 'Coleslaw Popeyes'];
        $foods[] = ['fastfood_popeyes', 'Biscuit', 200, 4.0, 28.0, 9.0, 1.0, 60, 'Biscuit Popeyes per porsi'];
        $foods[] = ['fastfood_popeyes', 'Apple Pie', 240, 2.0, 34.0, 11.0, 2.0, 90, 'Apple pie Popeyes per porsi'];

        // === FAST FOOD - WENDY'S ===
        $foods[] = ['fastfood_wendys', 'Dave Single', 570, 27.0, 44.0, 32.0, 3.0, 200, 'Dave Single Wendy per porsi'];
        $foods[] = ['fastfood_wendys', 'Dave Double', 830, 43.0, 46.0, 52.0, 4.0, 280, 'Dave Double Wendy per porsi'];
        $foods[] = ['fastfood_wendys', 'Dave Triple', 1090, 59.0, 48.0, 72.0, 5.0, 360, 'Dave Triple Wendy per porsi'];
        $foods[] = ['fastfood_wendys', 'Cheeseburger', 290, 15.0, 32.0, 11.0, 2.0, 115, 'Cheeseburger Wendy'];
        $foods[] = ['fastfood_wendys', 'Hamburger', 240, 12.0, 30.0, 9.0, 2.0, 100, 'Hamburger Wendy'];
        $foods[] = ['fastfood_wendys', 'Chicken Sandwich', 420, 19.0, 39.0, 20.0, 2.0, 160, 'Chicken sandwich Wendy'];
        $foods[] = ['fastfood_wendys', 'Spicy Chicken Sandwich', 440, 19.0, 40.0, 21.0, 2.0, 160, 'Spicy chicken sandwich Wendy'];
        $foods[] = ['fastfood_wendys', 'French Fries Small', 230, 3.0, 29.0, 11.0, 2.0, 71, 'Kentang goreng small Wendy'];
        $foods[] = ['fastfood_wendys', 'French Fries Medium', 320, 4.0, 42.0, 15.0, 3.0, 117, 'Kentang goreng medium Wendy'];
        $foods[] = ['fastfood_wendys', 'French Fries Large', 490, 6.0, 64.0, 23.0, 5.0, 154, 'Kentang goreng large Wendy'];
        $foods[] = ['fastfood_wendys', 'Frosty Chocolate Small', 210, 5.0, 35.0, 7.0, 1.0, 250, 'Frosty coklat small Wendy'];
        $foods[] = ['fastfood_wendys', 'Frosty Chocolate Medium', 340, 8.0, 57.0, 11.0, 2.0, 400, 'Frosty coklat medium Wendy'];
        $foods[] = ['fastfood_wendys', 'Frosty Vanilla Small', 200, 5.0, 34.0, 6.0, 1.0, 250, 'Frosty vanilla small Wendy'];

        // === JUNK FOOD / SNACK ===
        $foods[] = ['junkfood', 'Kentang Goreng Keripik', 160, 2.0, 15.0, 10.0, 1.0, 50, 'Keripik kentang per 50g'];
        $foods[] = ['junkfood', 'Cheetos', 160, 2.0, 15.0, 10.0, 1.0, 30, 'Cheetos per 30g'];
        $foods[] = ['junkfood', 'Lays Classic', 160, 2.0, 15.0, 10.0, 1.0, 30, 'Lays classic per 30g'];
        $foods[] = ['junkfood', 'Pringles Original', 150, 2.0, 15.0, 10.0, 1.0, 30, 'Pringles original per 30g'];
        $foods[] = ['junkfood', 'Doritos Nacho', 140, 2.0, 14.0, 8.0, 1.0, 30, 'Doritos nacho per 30g'];
        $foods[] = ['junkfood', 'Oreo Cookies', 140, 1.0, 21.0, 6.0, 0.5, 30, 'Oreo cookies per 30g'];
        $foods[] = ['junkfood', 'Choco Pie', 200, 3.0, 28.0, 9.0, 1.0, 60, 'Choco pie per buah'];
        $foods[] = ['junkfood', 'KitKat', 220, 3.0, 28.0, 11.0, 1.0, 45, 'KitKat per 45g'];
        $foods[] = ['junkfood', 'Snickers', 250, 4.0, 33.0, 12.0, 1.0, 60, 'Snickers per 60g'];
        $foods[] = ['junkfood', 'Twix', 250, 3.0, 32.0, 12.0, 1.0, 50, 'Twix per 50g'];
        $foods[] = ['junkfood', 'Mars', 230, 3.0, 32.0, 10.0, 1.0, 55, 'Mars bar per 55g'];
        $foods[] = ['junkfood', 'Mentos', 100, 0.0, 25.0, 0.0, 0.0, 30, 'Mentos per 30g'];
        $foods[] = ['junkfood', 'Popcorn Butter', 300, 4.0, 25.0, 20.0, 3.0, 100, 'Popcorn mentega per 100g'];
        $foods[] = ['junkfood', 'Popcorn Caramel', 350, 3.0, 40.0, 20.0, 2.0, 100, 'Popcorn karamel per 100g'];
        $foods[] = ['junkfood', 'Nachos Cheese', 200, 3.0, 20.0, 12.0, 2.0, 100, 'Nachos keju per 100g'];
        $foods[] = ['junkfood', 'Hot Dog', 290, 10.0, 30.0, 15.0, 1.0, 100, 'Hot dog per porsi'];
        $foods[] = ['junkfood', 'Corn Dog', 220, 6.0, 25.0, 10.0, 1.0, 80, 'Corn dog per buah'];
        $foods[] = ['junkfood', 'Pizza Slice Pepperoni', 280, 12.0, 30.0, 12.0, 2.0, 100, 'Irisan pizza pepperoni per 100g'];
        $foods[] = ['junkfood', 'Fried Chicken Bucket', 1500, 90.0, 50.0, 100.0, 5.0, 800, 'Ayam goreng bucket per 800g'];
        $foods[] = ['junkfood', 'Ice Cream Cone Soft Serve', 200, 5.0, 32.0, 6.0, 0.0, 100, 'Soft serve cone per porsi'];
        $foods[] = ['junkfood', 'Milkshake Chocolate', 420, 10.0, 60.0, 16.0, 2.0, 355, 'Milkshake coklat per gelas'];
        $foods[] = ['junkfood', 'Milkshake Strawberry', 400, 9.0, 58.0, 15.0, 1.0, 355, 'Milkshake strawberry per gelas'];
        $foods[] = ['junkfood', 'Coca Cola Can', 150, 0.0, 39.0, 0.0, 0.0, 330, 'Coca cola kaleng (330ml)'];
        $foods[] = ['junkfood', 'Sprite Can', 140, 0.0, 38.0, 0.0, 0.0, 330, 'Sprite kaleng (330ml)'];
        $foods[] = ['junkfood', 'Fanta Can', 150, 0.0, 39.0, 0.0, 0.0, 330, 'Fanta kaleng (330ml)'];
        $foods[] = ['junkfood', 'Energy Drink', 110, 0.0, 28.0, 0.0, 0.0, 250, 'Minuman energi per kaleng (250ml)'];
        $foods[] = ['junkfood', 'Sports Drink', 80, 0.0, 21.0, 0.0, 0.0, 500, 'Minuman olahraga per botol (500ml)'];

        // === WESTERN FOOD ===
        $foods[] = ['western', 'Spaghetti Bolognese', 420, 18.0, 45.0, 18.0, 3.0, 250, 'Spaghetti bolognese per porsi'];
        $foods[] = ['western', 'Spaghetti Carbonara', 450, 15.0, 48.0, 22.0, 2.0, 250, 'Spaghetti carbonara per porsi'];
        $foods[] = ['western', 'Lasagna', 350, 15.0, 30.0, 18.0, 3.0, 200, 'Lasagna per porsi'];
        $foods[] = ['western', 'Fettuccine Alfredo', 520, 18.0, 55.0, 25.0, 2.0, 250, 'Fettuccine alfredo per porsi'];
        $foods[] = ['western', 'Grilled Cheese Sandwich', 320, 15.0, 30.0, 15.0, 2.0, 120, 'Grilled cheese sandwich per porsi'];
        $foods[] = ['western', 'Club Sandwich', 450, 20.0, 45.0, 18.0, 3.0, 200, 'Club sandwich per porsi'];
        $foods[] = ['western', 'Caesar Salad', 200, 10.0, 15.0, 12.0, 4.0, 200, 'Caesar salad per porsi'];
        $foods[] = ['western', 'Greek Salad', 180, 8.0, 12.0, 12.0, 5.0, 200, 'Greek salad per porsi'];
        $foods[] = ['western', 'Steak Ribeye', 350, 35.0, 0.0, 22.0, 0.0, 200, 'Steak ribeye per 200g'];
        $foods[] = ['western', 'Steak Sirloin', 300, 32.0, 0.0, 18.0, 0.0, 200, 'Steak sirloin per 200g'];
        $foods[] = ['western', 'Grilled Salmon', 280, 25.0, 0.0, 18.0, 0.0, 150, 'Ikan salmon panggang per 150g'];
        $foods[] = ['western', 'Fish and Chips', 450, 20.0, 40.0, 22.0, 3.0, 300, 'Fish and chips per porsi'];
        $foods[] = ['western', 'Mashed Potato', 110, 2.0, 18.0, 4.0, 1.0, 100, 'Mashed potato per porsi'];
        $foods[] = ['western', 'Baked Potato', 160, 4.0, 37.0, 0.2, 4.0, 200, 'Kentang panggang per 200g'];
        $foods[] = ['western', 'Onion Soup', 150, 5.0, 15.0, 8.0, 2.0, 250, 'Sup bawang per porsi'];

        // === JAPANESE FOOD ===
        $foods[] = ['japanese', 'Sushi Set', 250, 12.0, 35.0, 5.0, 2.0, 200, 'Sushi set per porsi'];
        $foods[] = ['japanese', 'Sashimi Salmon', 180, 20.0, 2.0, 10.0, 0.0, 150, 'Sashimi salmon per 150g'];
        $foods[] = ['japanese', 'Ramen Tonkotsu', 450, 18.0, 55.0, 18.0, 3.0, 350, 'Ramen tonkotsu per porsi'];
        $foods[] = ['japanese', 'Ramen Shoyu', 380, 15.0, 48.0, 14.0, 3.0, 350, 'Ramen shoyu per porsi'];
        $foods[] = ['japanese', 'Tempura Ebi', 220, 10.0, 20.0, 12.0, 2.0, 150, 'Tempura udang per porsi'];
        $foods[] = ['japanese', 'Tempura Sayur', 150, 3.0, 25.0, 5.0, 3.0, 150, 'Tempura sayur per porsi'];
        $foods[] = ['japanese', 'Yakitori', 150, 12.0, 5.0, 8.0, 1.0, 100, 'Yakitori per tusuk'];
        $foods[] = ['japanese', 'Takoyaki', 200, 6.0, 25.0, 8.0, 1.0, 100, 'Takoyaki per porsi'];
        $foods[] = ['japanese', 'Okonomiyaki', 250, 10.0, 30.0, 10.0, 3.0, 150, 'Okonomiyaki per porsi'];
        $foods[] = ['japanese', 'Miso Soup', 40, 2.0, 5.0, 1.0, 1.0, 200, 'Sup miso per porsi'];
        $foods[] = ['japanese', 'Edamame', 120, 11.0, 10.0, 5.0, 5.0, 100, 'Edamame rebus per 100g'];
        $foods[] = ['japanese', 'Gyoza', 180, 6.0, 22.0, 7.0, 2.0, 100, 'Gyoza per porsi'];
        $foods[] = ['japanese', 'Katsu Don', 550, 25.0, 60.0, 20.0, 3.0, 300, 'Katsu don per porsi'];
        $foods[] = ['japanese', 'Tonkatsu', 300, 20.0, 10.0, 18.0, 2.0, 150, 'Tonkatsu per porsi'];
        $foods[] = ['japanese', 'Curry Rice', 450, 10.0, 65.0, 15.0, 4.0, 300, 'Japanese curry rice per porsi'];

        // === KOREAN FOOD ===
        $foods[] = ['korean', 'Kimchi Fried Rice', 400, 10.0, 55.0, 15.0, 4.0, 250, 'Kimchi fried rice per porsi'];
        $foods[] = ['korean', 'Bibimbap', 450, 15.0, 60.0, 18.0, 5.0, 300, 'Bibimbap per porsi'];
        $foods[] = ['korean', 'Bulgogi', 250, 20.0, 15.0, 12.0, 2.0, 150, 'Bulgogi daging sapi per 150g'];
        $foods[] = ['korean', 'Tteokbokki', 300, 6.0, 55.0, 5.0, 3.0, 200, 'Tteokbokki per porsi'];
        $foods[] = ['korean', 'Samgyeopsal', 350, 20.0, 0.0, 28.0, 0.0, 150, 'Daging babi panggang Korea'];
        $foods[] = ['korean', 'Japchae', 280, 8.0, 45.0, 8.0, 3.0, 200, 'Japchae per porsi'];
        $foods[] = ['korean', 'Kimchi', 30, 2.0, 5.0, 0.5, 3.0, 100, 'Kimchi per 100g'];

        // === CHINESE FOOD ===
        $foods[] = ['chinese', 'Nasi Goreng Tionghoa', 350, 12.0, 45.0, 12.0, 3.0, 250, 'Nasi goreng ala Tionghoa'];
        $foods[] = ['chinese', 'Mie Goreng Tionghoa', 320, 10.0, 45.0, 10.0, 2.0, 250, 'Mie goreng ala Tionghoa'];
        $foods[] = ['chinese', 'Capcay', 150, 6.0, 15.0, 8.0, 4.0, 200, 'Capcay sayur per porsi'];
        $foods[] = ['chinese', 'Siomay Ayam', 140, 6.0, 12.0, 7.0, 1.0, 100, 'Siomay ayam per porsi'];
        $foods[] = ['chinese', 'Pangsit Goreng', 180, 4.0, 20.0, 9.0, 1.0, 80, 'Pangsit goreng per porsi'];
        $foods[] = ['chinese', 'Tahu Goreng Kecap', 160, 8.0, 8.0, 10.0, 1.0, 100, 'Tahu goreng kecap per porsi'];
$foods[] = ['chinese', 'Bakso Chinese', 120, 8.0, 10.0, 5.0, 0.5, 100, 'Bakso ala Tionghoa'];

// === EXTRA JUNK FOOD & SNACK (to reach 500 total) ===
$foods[] = ['junkfood', 'Chicken Nuggets 10pcs', 470, 24.0, 29.0, 28.0, 2.0, 155, 'Chicken nuggets 10 potong'];
$foods[] = ['junkfood', 'Mozzarella Sticks', 320, 12.0, 25.0, 20.0, 2.0, 100, 'Mozzarella sticks per porsi'];
$foods[] = ['junkfood', 'Jalapeno Poppers', 280, 6.0, 20.0, 18.0, 3.0, 100, 'Jalapeno poppers per porsi'];
$foods[] = ['junkfood', 'Loaded Nachos', 350, 8.0, 30.0, 22.0, 4.0, 150, 'Nachos lengkap dengan keju dan daging'];
$foods[] = ['junkfood', 'Cheese Dog', 340, 12.0, 32.0, 18.0, 1.0, 120, 'Hot dog dengan keju per porsi'];
$foods[] = ['junkfood', 'Chili Cheese Fries', 380, 10.0, 35.0, 22.0, 4.0, 150, 'Kentang goreng chili keju'];
$foods[] = ['junkfood', 'Poutine', 420, 12.0, 40.0, 25.0, 3.0, 200, 'Poutine kentang juju keju dan gravy'];
$foods[] = ['junkfood', 'Chicken Tenders 5pcs', 380, 20.0, 25.0, 22.0, 2.0, 150, 'Chicken tenders 5 potong'];
$foods[] = ['junkfood', 'Fish Fillet Sandwich', 380, 14.0, 40.0, 18.0, 2.0, 150, 'Sandwich ikan fillet per porsi'];
$foods[] = ['junkfood', 'Grilled Cheese', 320, 12.0, 30.0, 15.0, 1.0, 100, 'Roti bakar keju per porsi'];
$foods[] = ['junkfood', 'Sloppy Joe', 350, 15.0, 35.0, 15.0, 3.0, 150, 'Sloppy joe sandwich per porsi'];
$foods[] = ['junkfood', 'Meatball Sub', 420, 20.0, 40.0, 18.0, 3.0, 200, 'Sub bakso daging per porsi'];
$foods[] = ['junkfood', 'Philly Cheesesteak', 450, 22.0, 42.0, 20.0, 3.0, 220, 'Philly cheesesteak sandwich'];
$foods[] = ['junkfood', 'Buffalo Wings 6pcs', 450, 25.0, 10.0, 32.0, 1.0, 180, 'Sayap ayam buffalo 6 potong'];
$foods[] = ['junkfood', 'Buffalo Wings 12pcs', 900, 50.0, 20.0, 64.0, 2.0, 360, 'Sayap ayam buffalo 12 potong'];
$foods[] = ['junkfood', 'Chicken Quesadilla', 520, 22.0, 45.0, 25.0, 4.0, 200, 'Quesadilla ayam per porsi'];
$foods[] = ['junkfood', 'Beef Quesadilla', 560, 26.0, 45.0, 28.0, 4.0, 200, 'Quesadilla daging sapi per porsi'];
$foods[] = ['junkfood', 'Cheese Pizza Slice', 280, 12.0, 32.0, 12.0, 2.0, 100, 'Irisan pizza keju per 100g'];
$foods[] = ['junkfood', 'Pepperoni Pizza Slice', 310, 13.0, 32.0, 15.0, 2.0, 100, 'Irisan pizza pepperoni per 100g'];
$foods[] = ['junkfood', 'Supreme Pizza Slice', 340, 15.0, 35.0, 16.0, 3.0, 100, 'Irisan pizza supreme per 100g'];
$foods[] = ['junkfood', 'Hawaiian Pizza Slice', 300, 12.0, 35.0, 12.0, 2.0, 100, 'Irisan pizza hawaiian per 100g'];
$foods[] = ['junkfood', 'Meat Lovers Pizza Slice', 380, 18.0, 35.0, 18.0, 2.0, 100, 'Irisan pizza meat lovers per 100g'];
$foods[] = ['junkfood', 'Vegetable Pizza Slice', 260, 10.0, 34.0, 10.0, 4.0, 100, 'Irisan pizza sayur per 100g'];
$foods[] = ['junkfood', 'Chicken Parmesan', 450, 25.0, 35.0, 22.0, 3.0, 200, 'Chicken parmesan per porsi'];
$foods[] = ['junkfood', 'Eggplant Parmesan', 320, 10.0, 35.0, 15.0, 5.0, 200, 'Eggplant parmesan per porsi'];
$foods[] = ['junkfood', 'Spaghetti Meatballs', 480, 20.0, 55.0, 20.0, 4.0, 300, 'Spaghetti dengan bakso daging'];
$foods[] = ['junkfood', 'Fettuccine Alfredo', 520, 18.0, 55.0, 25.0, 2.0, 300, 'Fettuccine alfredo per porsi'];
$foods[] = ['junkfood', 'Mac and Cheese', 380, 12.0, 40.0, 18.0, 2.0, 200, 'Makaroni keju per porsi'];
$foods[] = ['junkfood', 'Cinnamon Roll', 420, 6.0, 55.0, 20.0, 3.0, 100, 'Cinnamon roll per buah'];
$foods[] = ['junkfood', 'Apple Fritter', 350, 4.0, 45.0, 18.0, 2.0, 90, 'Apel goreng isi per buah'];
$foods[] = ['junkfood', 'Blueberry Muffin', 350, 6.0, 42.0, 18.0, 2.0, 95, 'Muffin blueberry per buah'];

foreach ($foods as $index => [$category, $name, $calories, $protein, $carbs, $fat, $fiber, $serving, $desc]) {
            Food::create([
                'category' => $category,
                'name' => $name,
                'calories' => (int) $calories,
                'protein_g' => (float) $protein,
                'carbs_g' => (float) $carbs,
                'fat_g' => (float) $fat,
                'fiber_g' => $fiber ? (float) $fiber : null,
                'serving_size_ml' => (int) $serving,
                'description' => $desc,
                'is_active' => true,
                'created_by' => $admin ? $admin->id : null,
            ]);
        }
    }
}
