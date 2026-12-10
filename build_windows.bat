@echo off
python -m pip install --upgrade pip
python -m pip install -r requirements.txt pyinstaller
pyinstaller --noconfirm --windowed --name PM --collect-all PySide6 main.py
echo Build complete. See dist\PM\
pause
