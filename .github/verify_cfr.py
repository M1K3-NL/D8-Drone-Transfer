import json
import subprocess
import sys
from fractions import Fraction

path = sys.argv[1]
count = int(sys.argv[2])
probe = json.loads(subprocess.check_output([
    "ffprobe", "-v", "error", "-select_streams", "v:0", "-show_streams",
    "-show_frames", "-of", "json", path
]))
stream = probe["streams"][0]
frames = probe["frames"]
assert stream["codec_name"] == "h264", stream
assert (stream["width"], stream["height"]) == (640, 360), stream
assert Fraction(stream["avg_frame_rate"]) == 25, stream
assert Fraction(stream["r_frame_rate"]) == 25, stream
assert len(frames) == count, len(frames)
assert Fraction(stream["duration"]) == Fraction(count, 25), stream
times = [Fraction(frame["best_effort_timestamp_time"]) for frame in frames]
assert times == [Fraction(i, 25) for i in range(count)], times
subprocess.run(["ffmpeg", "-v", "error", "-xerror", "-i", path, "-f", "null", "-"], check=True)
print(f"{path}: {count} frames, 25/1 CFR, 40 ms, 640x360, duration {count / 25:.3f}s, decode OK")
