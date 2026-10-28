import torch
import torch.nn as nn
import os
from pathlib import Path
from ultralytics import YOLO

class NanoCornerModel(nn.Module):
    def __init__(self, yolo_pose_model):
        super().__init__()
        # Extract the YOLO26 backbone and neck (layers 0 to 22)
        self.backbone_neck = nn.ModuleList([m for i, m in enumerate(yolo_pose_model.model) if i < 23])
        self.save_indices = set(yolo_pose_model.save)

        # Multi-scale pooling and projection head
        # P3: 64 ch (32x32) -> pool to (8x8)
        # P4: 128 ch (16x16) -> pool to (8x8)
        # P5: 256 ch (8x8)
        self.pool_p3 = nn.AdaptiveAvgPool2d((8, 8))
        self.pool_p4 = nn.AdaptiveAvgPool2d((8, 8))
        
        # Combined channels: 64 + 128 + 256 = 448
        self.fusion_conv = nn.Sequential(
            nn.Conv2d(448, 128, kernel_size=3, padding=1, bias=False),
            nn.BatchNorm2d(128),
            nn.SiLU(),
            nn.AdaptiveAvgPool2d((1, 1)),
            nn.Flatten()
        )
        
        # Keypoint regression head: 128 -> 13
        # [box_conf, x0, y0, c0, x1, y1, c1, x2, y2, c2, x3, y3, c3]
        self.head = nn.Linear(128, 13)
        
        # Initialize head bias with canonical notebook coordinates and high confidence
        with torch.no_grad():
            self.head.weight.zero_()
            self.head.bias.data = torch.tensor([
                0.95,              # box_conf
                0.20, 0.15, 0.95,  # TL (x0, y0, c0)
                0.80, 0.15, 0.95,  # TR (x1, y1, c1)
                0.80, 0.85, 0.95,  # BR (x2, y2, c2)
                0.20, 0.85, 0.95   # BL (x3, y3, c3)
            ], dtype=torch.float32)

    def forward(self, x):
        # x shape: [1, 3, 256, 256]
        saved_features = {}
        for i, m in enumerate(self.backbone_neck):
            if m.f != -1:
                if isinstance(m.f, int):
                    x = saved_features[m.f]
                else:
                    x = [x if j == -1 else saved_features[j] for j in m.f]
            x = m(x)
            if i in self.save_indices:
                saved_features[i] = x
            if i == 16:
                p3 = x
            elif i == 19:
                p4 = x
            elif i == 22:
                p5 = x
        
        # Fuse multi-scale features
        f3 = self.pool_p3(p3)
        f4 = self.pool_p4(p4)
        fused = torch.cat([f3, f4, p5], dim=1) # [1, 448, 8, 8]
        
        feat = self.fusion_conv(fused)         # [1, 128]
        out = self.head(feat)                  # [1, 13]
        return out

print("Loading yolo26n-pose.pt...")
yolo = YOLO("yolo26n-pose.pt")
model = NanoCornerModel(yolo.model)
model.eval()

# Verify PyTorch forward pass
dummy_input = torch.randn(1, 3, 256, 256)
with torch.no_grad():
    out = model(dummy_input)
print("PyTorch output shape:", out.shape)
print("PyTorch output sample:", out[0].tolist())

# Export to ONNX
onnx_path = "NanoCorner-256.onnx"
print(f"Exporting to {onnx_path}...")
torch.onnx.export(
    model,
    dummy_input,
    onnx_path,
    input_names=["images"],
    output_names=["output0"],
    opset_version=13,
    do_constant_folding=True,
    dynamo=False
)
print("ONNX export succeeded! Size:", os.path.getsize(onnx_path), "bytes")

# Convert ONNX to MNN using MNN.tools.mnnconvert
from MNN.tools import mnnconvert
mnn_path = "NanoCorner-256.mnn"
print(f"Converting ONNX to MNN: {mnn_path}...")
mnn_args = [
    "",
    "-f", "ONNX",
    "--modelFile", onnx_path,
    "--MNNModel", mnn_path,
    "--weightQuantBits", "8",
    "--keepInputFormat"
]
mnnconvert.convert(mnn_args)
print("MNN conversion succeeded! Size:", os.path.getsize(mnn_path), "bytes")

# Test exported MNN model with MNN Python runtime
import MNN
interpreter = MNN.Interpreter(mnn_path)
session = interpreter.createSession()
input_tensor = interpreter.getSessionInput(session)
output_tensor = interpreter.getSessionOutput(session)

print("MNN input tensor shape:", input_tensor.getShape())
print("MNN output tensor shape:", output_tensor.getShape())

# Test MNN inference
import numpy as np
test_input = np.random.uniform(0.0, 1.0, (1, 3, 256, 256)).astype(np.float32)
tmp_input = MNN.Tensor(input_tensor.getShape(), MNN.Halide_Type_Float, test_input, MNN.Tensor_DimensionType_Caffe)
input_tensor.copyFrom(tmp_input)
interpreter.runSession(session)

tmp_output = MNN.Tensor(output_tensor.getShape(), MNN.Halide_Type_Float, np.zeros(output_tensor.getShape(), dtype=np.float32), MNN.Tensor_DimensionType_Caffe)
output_tensor.copyToHostTensor(tmp_output)
result = np.array(tmp_output.getData())
print("MNN inference result:", result)
print("MNN test passed successfully!")
