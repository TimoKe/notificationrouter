"""A virtual Bluetooth speaker for the Android emulator, built on Google's Bumble.

Usage: virtual-speaker.py <address> <folder for its state> [<address of the phone>]
With the phone's address it connects by itself, like a real speaker that is switched on again. Otherwise it waits.
"""

import asyncio
import signal
import sys
import time

import bumble.logging
from bumble.a2dp import A2DP_SBC_CODEC_TYPE, SbcMediaCodecInformation, make_audio_sink_service_sdp_records
from bumble.avdtp import AVDTP_AUDIO_MEDIA_TYPE, Listener, MediaCodecCapabilities, Protocol
from bumble.core import PhysicalTransport
from bumble.device import Device, DeviceConfiguration
from bumble.transport import open_transport

Sbc = SbcMediaCodecInformation


def sbc():
    return MediaCodecCapabilities(
        media_type=AVDTP_AUDIO_MEDIA_TYPE,
        media_codec_type=A2DP_SBC_CODEC_TYPE,
        media_codec_information=Sbc(
            sampling_frequency=Sbc.SamplingFrequency.SF_48000 | Sbc.SamplingFrequency.SF_44100,
            channel_mode=Sbc.ChannelMode(0x0F),
            block_length=Sbc.BlockLength(0x0F),
            subbands=Sbc.Subbands(0x03),
            allocation_method=Sbc.AllocationMethod(0x03),
            minimum_bitpool_value=2,
            maximum_bitpool_value=53,
        ),
    )


async def main():
    address, state = sys.argv[1:3]
    phone = sys.argv[3] if len(sys.argv) > 3 else None
    stop = asyncio.Event()
    asyncio.get_running_loop().add_signal_handler(signal.SIGTERM, stop.set)

    def say(text):
        print(f"SPEAKER: {text}", flush=True)

    # Netsim reads the address back to front.
    reversed_address = ":".join(reversed(address.split(":")))
    async with await open_transport(f"android-netsim:address={reversed_address},name=speaker") as hci:
        config = DeviceConfiguration(
            name="Virtual speaker",
            class_of_device=0x240414,  # Audio, loudspeaker
            keystore=f"JsonKeyStore:{state}/keys.json",
            classic_enabled=True,
            le_enabled=False,
        )
        device = Device.from_config_with_hci(config, hci.source, hci.sink)
        device.sdp_service_records = {0x00010001: make_audio_sink_service_sdp_records(0x00010001)}
        connections = []

        def on_connection(connection):
            say(f"connected to {connection.peer_address}")
            connections.append(connection)

            def on_disconnection(reason):
                say(f"disconnected, reason {reason}")
                connections.remove(connection)

            connection.on("disconnection", on_disconnection)
            connection.on("pairing", lambda *_: say("paired"))
            connection.on("pairing_failure", lambda reason: say(f"pairing failed, {reason}"))

        device.on("connection", on_connection)
        await device.power_on()
        actual = device.public_address.to_string(with_type_qualifier=False)
        if actual != address:
            sys.exit(f"The speaker has address {actual} instead of {address}")
        say(f"on, address {actual}")

        last_audio = 0.0

        def on_packet(_):
            nonlocal last_audio
            now = time.monotonic()
            if now - last_audio > 1:
                say("receiving audio")
            last_audio = now

        def on_server(server):
            say("audio channel open")
            server.add_sink(sbc()).on("rtp_packet", on_packet)

        listener = Listener.for_device(device)
        listener.on("connection", on_server)
        await device.set_discoverable(True)
        await device.set_connectable(True)

        if phone:
            connection = await device.connect(phone, transport=PhysicalTransport.BR_EDR)
            await connection.authenticate()
            await connection.encrypt()
            server = await Protocol.connect(connection)
            listener.set_server(connection, server)
            on_server(server)

        await asyncio.wait(
            [asyncio.ensure_future(stop.wait()), asyncio.ensure_future(hci.source.terminated)],
            return_when=asyncio.FIRST_COMPLETED,
        )
        for connection in list(connections):
            await connection.disconnect()
        say("off")


bumble.logging.setup_basic_logging("INFO")
asyncio.run(main())
