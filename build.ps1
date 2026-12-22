param($Game='D:\mc\game',[switch]$Smoke)
$ErrorActionPreference='Stop'
Set-Location $PSScriptRoot
$v="$Game\versions\26.2"
$api=(Get-ChildItem "$v\mods\fabric-api-*+26.2.jar" | Select-Object -First 1).FullName
New-Item -Type Directory -Force build/api,build/classes | Out-Null
# Use both faces of the same model for observers; never change the seated player's tile.
$assets='resources/assets/jade_mahjong'
$watch='build/watch/assets/jade_mahjong'
New-Item -Type Directory -Force "$watch/models/item","$watch/items" | Out-Null
foreach($n in 0..33){
    $model=Get-Content "$assets/models/item/tile_$n.json" -Raw | ConvertFrom-Json -AsHashtable
    $front=$model.elements | Sort-Object { $_.from[2] } | Select-Object -First 1
    $back=$model.elements | Sort-Object { $_.to[2] } -Descending | Select-Object -First 1
    $back.faces.south=$front.faces.north
    $model | ConvertTo-Json -Depth 12 -Compress | Set-Content "$watch/models/item/watch_$n.json" -Encoding utf8NoBOM
    $item=@{model=@{type='minecraft:model';model="jade_mahjong:item/watch_$n"}}
    $item | ConvertTo-Json -Compress | Set-Content "$watch/items/watch_$n.json" -Encoding utf8NoBOM
}
Push-Location build/api
jar xf $api META-INF/jars
Pop-Location
$cp=@("$v\26.2.jar","build/api/META-INF/jars/*")
foreach($lib in (Get-Content "$v\26.2.json" -Raw | ConvertFrom-Json).libraries){
    $g,$a,$n,$classifier=$lib.name.Split(':')
    if(!$classifier -or $classifier -eq 'natives-windows'){
        $cp+="$Game\libraries\$($g.Replace('.','\'))\$a\$n\$a-$n.jar"
    }
}
$sources=(Get-ChildItem src/*.java).FullName
javac -proc:none -encoding UTF-8 --release 25 -classpath ($cp -join ';') -d build/classes $sources
if($LASTEXITCODE){throw 'Compile failed'}
javac --release 25 -encoding UTF-8 -cp build/classes -d build test/Test.java
if($LASTEXITCODE){throw 'Test compile failed'}
java -ea -cp 'build/classes;build' mj.Test
if($LASTEXITCODE){throw 'Tests failed'}
if($Smoke){
    $classpath="build/classes;build;"+($cp -join ';')
    javac -proc:none --release 25 -encoding UTF-8 -cp $classpath -d build test/Smoke.java
    if($LASTEXITCODE){throw 'Smoke test compile failed'}
    java -ea -cp $classpath mj.Smoke
    if($LASTEXITCODE){throw 'Smoke test failed'}
}
jar cf JadeMahjong-1.3.3+26.2.jar -C build/classes . -C resources . -C build/watch .
if($LASTEXITCODE){throw 'Packaging failed'}
jar cMf JadeMahjong-Resources-1.3.3.zip -C art pack.mcmeta -C resources assets -C build/watch assets
if($LASTEXITCODE){throw 'Resource packaging failed'}
