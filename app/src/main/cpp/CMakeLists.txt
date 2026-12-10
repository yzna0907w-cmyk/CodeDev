cmake_minimum_required(VERSION 3.22.1)
project(codedev_discord LANGUAGES CXX)

find_package(discord_partner_sdk REQUIRED CONFIG)

add_library(codedev_discord SHARED
    discord_bridge.cpp
)

target_compile_features(codedev_discord PRIVATE cxx_std_20)
target_link_libraries(codedev_discord
    PRIVATE
    discord_partner_sdk::discord_partner_sdk
    log
    android
)
