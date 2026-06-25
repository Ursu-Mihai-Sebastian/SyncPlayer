# SyncPlayer
Android music player application in Java that allows multiple phones to play music in perfect synchronization over a local Wi-Fi network.

## Features

Synchronized playback across multiple devices on the same Wi-Fi network

NTP-inspired clock sync to eliminate audio drift between devices

Controller / Worker roles — Controller controls, Workers follow automatically

Import songs from device storage or use bundled tracks

Add/remove songs from the playlist at runtime

Mini-player + full detail view with live seek bar

## How Sync Works
One device becomes the Controller (hosts a TCP server). Other devices connect as Workers. Before playing, the Worker sends a PING with a timestamp; the Master replies with a PONG including its own timestamps. The Worker calculates the clock offset and uses it to schedule all future playback commands at the exact right local time.

## Setup

Clone the repo and open in Android Studio
Place any .mp3 files you want bundled in res/raw/
Build and install on 2+ Android devices on the same Wi-Fi network
One device presses Host, others enter the Host's IP and press Join

## Project Structure

MainActivity.java — all app logic, networking, state management

Song.java — data model for both raw resource and URI-based songs

SongAdapter.java — RecyclerView adapter with active song highlighting

res/layout/activity_main.xml — main layout

res/layout/song_item.xml — single playlist row layout
